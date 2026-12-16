package pt.readroid.studio
import org.json.*

fun facts(j:JSONObject):String {
    val d=j.getJSONObject("deep")
    return listOf(
        "Serviços · "+j.getInt("services"),
        "Recetores · "+j.getInt("receivers"),
        "Fornecedores de conteúdo · "+j.getInt("providers"),
        "Atividades · "+j.getJSONArray("activities").length(),
        "Permissões declaradas · "+j.getJSONArray("permissions").length(),
        "Classes lidas na base · "+d.getInt("classes"),
        "Possíveis ecrãs por nome · "+d.getJSONArray("candidates").length(),
        "Layouts com elementos recuperados · "+j.optJSONArray("views")?.length(),
        "Tecnologias detetadas · "+d.getJSONArray("frameworks").join(", ").replace("\"",""),
        "A análise estática não confirma a navegação nem a necessidade de pedir permissões."
    ).joinToString("\n")
}
fun checks(j:JSONObject)=linkedMapOf("START" to "Comparar o arranque com o original.",
    "BACK" to "Testar a sequência de navegação e o botão Voltar.",
    "STATE" to "Comparar o estado após fechar e reabrir.").apply{
    if(j.optInt("services")>0)put("SERVICE","Verificar o ciclo de vida dos serviços declarados.")
    if(j.optInt("splits")>0)put("SPLITS","Confirmar os módulos e a configuração de idioma.")
    if((j.optJSONArray("views")?.length() ?: 0) > 0)put("XML","Comparar textos e controlos recuperados com o original.")
    if(j.optJSONObject("deep")?.optJSONArray("frameworks")?.toString()?.contains("Compose")==true)put("COMPOSE","Mapear ecrãs Compose com capturas e ações reais.")
}
fun verifiedPlan(j:JSONObject,a:Answer):Answer{
    val allowed=checks(j)
    val ids=runCatching{
        val arr=JSONObject(a.body).getJSONArray("tests")
        require(arr.length() in 1..5 && !a.partial)
        (0 until arr.length()).map{arr.getString(it)}.distinct().also{require(it.all(allowed::containsKey))}
    }.getOrNull()
    val tasks=(ids?:allowed.keys.take(3)).joinToString("\n"){ "• "+allowed.getValue(it) }
    return Answer(facts(j)+"\n\n"+(if(ids==null)"Plano local · resposta da IA rejeitada" else "Testes priorizados pela IA")+"\n"+tasks,false,if(ids==null)"fallback" else "validated")
}
