package com.free.camrecstudio.streaming

/** Estado de la transmisión en vivo (independiente de la grabación). */
enum class StreamState { IDLE, CONNECTING, LIVE, FAILED, STOPPED }
