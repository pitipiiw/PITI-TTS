import { WebSocketServer, WebSocket } from "ws";
import {
    TikTokLiveConnection,
    WebcastEvent,
    ControlEvent
} from "tiktok-live-connector";

const PORT = process.env.PORT || 8080;

const wss = new WebSocketServer({
    host: "0.0.0.0",
    port: PORT
});

let liveConnection = null;
let currentUsername = "";

function sendToAll(data) {
    const message = JSON.stringify(data);

    wss.clients.forEach(client => {
        if (client.readyState === WebSocket.OPEN) {
            client.send(message);
        }
    });
}

function sendStatus(message) {
    sendToAll({
        type: "status",
        message
    });
}

async function disconnectLive() {
    if (liveConnection) {
        try {
            await liveConnection.disconnect();
        } catch (error) {
            console.error("Disconnect error:", error.message);
        }

        liveConnection = null;
        currentUsername = "";
    }
}

async function connectLive(username) {
    username = String(username || "")
        .replace("@", "")
        .trim();

    if (!username) {
        sendStatus("Username TikTok belum diisi");
        return;
    }

    await disconnectLive();

    currentUsername = username;

    const connection = new TikTokLiveConnection(username, {
        enableExtendedGiftInfo: true
    });

    liveConnection = connection;

    connection.on(ControlEvent.ERROR, ({ info, exception }) => {
        console.error("TikTok error:", info, exception);
        sendStatus("Error koneksi TikTok: " + (info || "Unknown error"));
    });

    connection.on(WebcastEvent.CHAT, event => {
        sendToAll({
            type: "comment",
            username:
                event.user?.nickname ||
                event.user?.displayId ||
                "Viewer",
            comment: event.content || ""
        });
    });

    connection.on(WebcastEvent.GIFT, event => {
        if (
            event.gift?.type === 1 &&
            event.repeatEnd !== 1
        ) {
            return;
        }

        sendToAll({
            type: "gift",
            username:
                event.user?.nickname ||
                event.user?.displayId ||
                "Viewer",
            gift: event.gift?.name || ""
        });
    });

    connection.on(WebcastEvent.MEMBER, event => {
        sendToAll({
            type: "join",
            username:
                event.user?.nickname ||
                event.user?.displayId ||
                "Viewer"
        });
    });

    connection.on(WebcastEvent.FOLLOW, event => {
        sendToAll({
            type: "follow",
            username:
                event.user?.nickname ||
                event.user?.displayId ||
                "Viewer"
        });
    });

    try {
        const state = await connection.connect();

        if (liveConnection === connection) {
            sendStatus(
                "Terhubung ke TikTok LIVE: @" + username
            );

            console.log("Connected to room:", state.roomId);
        }
    } catch (error) {
        console.error("Connection failed:", error);

        if (liveConnection === connection) {
            liveConnection = null;
            currentUsername = "";
        }

        sendStatus("Gagal terhubung: " + error.message);
    }
}

wss.on("connection", socket => {
    console.log("Android PIW TTS terhubung");

    socket.on("message", async raw => {
        try {
            const data = JSON.parse(raw.toString());

            if (data.action === "connect") {
                await connectLive(data.username);
            }

            if (data.action === "disconnect") {
                await disconnectLive();
                sendStatus("Koneksi TikTok dihentikan");
            }

        } catch (error) {
            console.error("Message error:", error);
        }
    });

    socket.on("close", () => {
        console.log("Android terputus");
    });
});

console.log("PIW TTS Server berjalan pada port " + PORT);
