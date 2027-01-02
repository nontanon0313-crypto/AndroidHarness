package com.androidharness.app.automation

import org.junit.Assert.assertEquals
import org.junit.Test

class NetFailureTest {
    @Test fun dnsIsNotTimeout() {
        // 01/02 21:59 の書き戻しの失敗（UnknownHostException）は時間切れと別に数える。
        assertEquals(NetFailure.DNS, NetFailure.ofThrowable(java.net.UnknownHostException("api.github.com")))
        assertEquals(NetFailure.DNS, NetFailure.ofThrowable(java.io.IOException("wrap", java.net.UnknownHostException("x"))))
    }

    @Test fun timeouts() {
        assertEquals(NetFailure.CONNECT_TIMEOUT, NetFailure.ofThrowable(java.net.SocketTimeoutException("failed to connect to api.github.com")))
        assertEquals(NetFailure.READ_TIMEOUT, NetFailure.ofThrowable(java.net.SocketTimeoutException("timeout")))
        // OkHttp の呼び出し全体の上限。
        assertEquals(NetFailure.READ_TIMEOUT, NetFailure.ofThrowable(java.io.InterruptedIOException("timeout")))
        assertEquals(NetFailure.CANCELLED, NetFailure.ofThrowable(java.io.InterruptedIOException("Canceled")))
    }

    @Test fun otherThrowables() {
        assertEquals(NetFailure.NO_NETWORK, NetFailure.ofThrowable(java.net.ConnectException("refused")))
        assertEquals(NetFailure.TLS, NetFailure.ofThrowable(javax.net.ssl.SSLHandshakeException("bad")))
        assertEquals(NetFailure.CONN_LOST, NetFailure.ofThrowable(java.io.IOException("unexpected end of stream")))
        assertEquals(NetFailure.INTERNAL, NetFailure.ofThrowable(IllegalStateException("x")))
        assertEquals(NetFailure.UNKNOWN, NetFailure.ofThrowable(null))
    }

    @Test fun http() {
        assertEquals(NetFailure.RATE_LIMIT, NetFailure.ofHttp(403, "{\"message\":\"API rate limit exceeded\"}"))
        assertEquals(NetFailure.RATE_LIMIT, NetFailure.ofHttp(429, ""))
        assertEquals(NetFailure.AUTH, NetFailure.ofHttp(401, "Bad credentials"))
        assertEquals(NetFailure.SIZE, NetFailure.ofHttp(422, "content is too large"))
        assertEquals(NetFailure.CONFLICT, NetFailure.ofHttp(409, "does not match"))
        assertEquals(NetFailure.CONFLICT, NetFailure.ofHttp(422, "sha wasn't supplied"))
        assertEquals(NetFailure.SERVER, NetFailure.ofHttp(502, ""))
        assertEquals(NetFailure.HTTP, NetFailure.ofHttp(404, "Not Found"))
    }
}
