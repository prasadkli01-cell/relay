package dev.venice.relay.net

import org.json.JSONObject

const val SERVICE_TYPE = "_relay._tcp."
const val TXT_NAME = "n"
const val TXT_TOKEN = "t"

object Msg {
    const val OFFER = "offer"
    const val ANSWER = "answer"
    const val ICE = "ice"
    const val BYE = "bye"
    const val CONTROL = "ctl"

    fun offer(sdp: String) = JSONObject().put("t", OFFER).put("sdp", sdp).toString()
    fun answer(sdp: String) = JSONObject().put("t", ANSWER).put("sdp", sdp).toString()
    fun ice(candidate: String, mid: String, index: Int) =
        JSONObject().put("t", ICE).put("c", candidate).put("mid", mid).put("i", index).toString()

    fun bye() = JSONObject().put("t", BYE).toString()
    fun control(payload: String) = JSONObject().put("t", CONTROL).put("d", payload).toString()
}
