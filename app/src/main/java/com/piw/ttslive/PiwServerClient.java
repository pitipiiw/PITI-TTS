package com.piw.ttslive;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.json.JSONObject;

import java.net.URI;

public class PiwServerClient {

    public interface Listener {
        void onConnected();
        void onDisconnected();
        void onStatus(String message);
        void onError(String message);
        void onEvent(String type, String username, String content);
    }

    private WebSocketClient client;
    private final Listener listener;

    public PiwServerClient(Listener listener) {
        this.listener = listener;
    }

    public void connect(String serverUrl, String username) {
        try {
            disconnect();

            URI uri = URI.create(serverUrl);

            client = new WebSocketClient(uri) {

                @Override
                public void onOpen(ServerHandshake handshake) {
                    if (listener != null) {
                        listener.onConnected();
                    }

                    try {
                        JSONObject data = new JSONObject();
                        data.put("action", "connect");
                        data.put("username", username);

                        send(data.toString());
                    } catch (Exception e) {
                        if (listener != null) {
                            listener.onError(e.getMessage());
                        }
                    }
                }

                @Override
                public void onMessage(String message) {
                    try {
                        JSONObject data = new JSONObject(message);

                        String type = data.optString("type", "");
                        String user = data.optString("username", "");
                        String content = "";

                        switch (type) {
                            case "comment":
                                content = data.optString("comment", "");
                                break;

                            case "gift":
                                content = data.optString("gift", "");
                                break;

                            case "status":
                                if (listener != null) {
                                    listener.onStatus(
                                        data.optString("message", "")
                                    );
                                }
                                return;

                            case "error":
                                if (listener != null) {
                                    listener.onError(
                                        data.optString("message", "")
                                    );
                                }
                                return;

                            case "join":
                            case "follow":
                                break;

                            default:
                                return;
                        }

                        if (listener != null) {
                            listener.onEvent(type, user, content);
                        }

                    } catch (Exception e) {
                        if (listener != null) {
                            listener.onError(e.getMessage());
                        }
                    }
                }

                @Override
                public void onClose(
                    int code,
                    String reason,
                    boolean remote
                ) {
                    if (listener != null) {
                        listener.onDisconnected();
                    }
                }

                @Override
                public void onError(Exception e) {
                    if (listener != null) {
                        listener.onError(
                            e != null ? e.getMessage() : "WebSocket error"
                        );
                    }
                }
            };

            client.connect();

        } catch (Exception e) {
            if (listener != null) {
                listener.onError(e.getMessage());
            }
        }
    }

    public void disconnect() {
        if (client != null) {
            try {
                if (client.isOpen()) {
                    JSONObject data = new JSONObject();
                    data.put("action", "disconnect");
                    client.send(data.toString());
                }

                client.close();

            } catch (Exception ignored) {
            }

            client = null;
        }
    }

    public boolean isConnected() {
        return client != null && client.isOpen();
    }
}
