package com.dglab.coyotev3.control

import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import java.net.InetSocketAddress

class ExternalWebSocketServer(
    port: Int,
    private val onCommand: (String) -> String,
    private val onLog: (String) -> Unit
) : WebSocketServer(InetSocketAddress(port)) {

    override fun onOpen(conn: WebSocket, handshake: ClientHandshake) {
        onLog("WS 客户端连接: ${conn.remoteSocketAddress}")
    }

    override fun onClose(conn: WebSocket?, code: Int, reason: String?, remote: Boolean) {
        onLog("WS 客户端断开: code=$code reason=${reason ?: ""}")
    }

    override fun onMessage(conn: WebSocket, message: String) {
        val response = onCommand(message)
        conn.send(response)
    }

    override fun onError(conn: WebSocket?, ex: Exception) {
        onLog("WS 错误: ${ex.message ?: ex.javaClass.simpleName}")
    }

    override fun onStart() {
        onLog("WS 服务已启动: ws://0.0.0.0:$port")
    }
}
