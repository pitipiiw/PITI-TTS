const WebSocket = require("ws");
const { WebcastPushConnection } = require("tiktok-live-connector");

const PORT = process.env.PORT || 8080;
const wss = new WebSocket.Server({ port: PORT });

let liveConnection = null;

function broadcast(data) {
    const message = JSON.stringify(data);

    wss.clients.forEach(client => {
        if (client.readyState === WebSocket.OPEN) {
            client.send(message);
        }
    });
}

wss.on("connection", socket => {
    console.log("PIW TTS Android terhubung");

    socket.on("message", async raw => {
        try {
            const data = JSON.parse(raw.toString());

            if (data.action === "connect") {
                const username = data.username.replace("@", "").trim();

                if (!username) return;

                if (liveConnection) {
                    await liveConnection.disconnect();
                }

                liveConnection = new WebcastPushConnection(username);

                liveConnection.on("chat", event => {
                    broadcast({
                        type: "comment",
                        username: event.nickname || event.uniqueId,
                        comment: event.comment || ""
                    });
                });

                liveConnection.on("gift", event => {
                    broadcast({
                        type: "gift",
                        username: event.nickname || event.uniqueId,
                        gift: event.giftName || ""
                    });
                });

                liveConnection.on("member", event => {
                    broadcast({
                        type: "join",
                        username: event.nickname || event.uniqueId
                    });
                });

                liveConnection.on("follow", event => {
                    broadcast({
                        type: "follow",
                        username: event.nickname || event.uniqueId
                    });
                });

                try {
                    await liveConnection.connect();
                    socket.send(JSON.stringify({
                        type: "status",
                        message: "TikTok LIVE terhubung"
                    }));
                } catch (error) {
                    socket.send(JSON.stringify({
                        type: "error",
                        message: error.message
                    }));
                }
            }

            if (data.action === "disconnect" && liveConnection) {
                await liveConnection.disconnect();
                liveConnection = null;
            }

        } catch (error) {
            console.error(error);
        }
    });

    socket.on("close", () => {
        console.log("Android terputus");
    });
});

console.log("PIW TTS Server berjalan di port " + PORT);
