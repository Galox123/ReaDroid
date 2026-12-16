package pt.readroid.studio

import org.json.*

val providers=linkedMapOf(
    "NVIDIA" to "https://integrate.api.nvidia.com/v1/chat/completions",
    "OpenAI" to "https://api.openai.com/v1/chat/completions",
    "Gemini" to "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
    "OpenRouter" to "https://openrouter.ai/api/v1/chat/completions",
    "Personalizado" to ""
)
fun validateEndpoint(url:String){
    val u=runCatching{java.net.URI(url)}.getOrNull()
    require(u!=null && u.scheme=="https" && !u.host.isNullOrBlank() && u.userInfo==null && u.query==null && u.fragment==null && u.path.endsWith("/chat/completions")){"Usa o URL HTTPS completo terminado em /chat/completions, sem chave."}
}
data class Answer(val body:String,val partial:Boolean,val reason:String)
fun parseAnswer(raw:String):Answer{
    val c=runCatching{JSONObject(raw).getJSONArray("choices").getJSONObject(0)}.getOrNull()
        ?:error("Resposta incompatível com Chat Completions.")
    val reason=if(c.isNull("finish_reason"))"desconhecido" else c.optString("finish_reason").take(40)
    val value=c.optJSONObject("message")?.opt("content")
    val body=when(value){
        is String->value
        is JSONArray->(0 until value.length()).joinToString("\n"){value.optJSONObject(it)?.optString("text").orEmpty()}
        else->""
    }.trim()
    check(body.isNotBlank()){when(reason){
        "length"->"Limite atingido sem texto final. Experimenta um modelo com menos raciocínio."
        "content_filter"->"Resposta bloqueada pelo fornecedor."
        else->"O modelo não devolveu texto ($reason). Verifica a compatibilidade."
    }}
    return Answer(body.take(32000),reason!="stop" || body.length>32000,if(body.length>32000)"limite local" else reason)
}
fun requestBody(p:String,m:String,msg:String,prior:String,test:Boolean):JSONObject{
    val messages=JSONArray()
    fun add(role:String,text:String){ messages.put(JSONObject().put("role",role).put("content",text)) }
    add("user",msg)
    if(prior.isNotEmpty()){add("assistant",prior);add("user","Continua a partir da última frase, sem repetir.")}
    return JSONObject().put("model",m).put("messages",messages).put("stream",false)
        .put(if(p=="OpenAI")"max_completion_tokens" else "max_tokens",if(test)512 else 6000)
        .apply{if(p=="NVIDIA" && m=="nvidia/nemotron-3.5-super-vl-120b-a12b")put("reasoning_effort","none")}
}
