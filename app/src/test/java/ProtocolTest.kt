package pt.readroid.studio
import org.junit.Test
import org.junit.Assert.*
class ProtocolTest {
    private fun answer(end:String,text:String)=parseAnswer("""{"choices":[{"finish_reason":"$end","message":{"content":"$text"}}]}""")
    @Test fun truncated(){assertEquals(Answer("exemplo",true,"length"),answer("length","exemplo"))}
    @Test fun normal(){assertFalse(answer("stop","OK").partial)}
    @Test fun empty(){assertTrue(runCatching{answer("length","")}.exceptionOrNull()?.message?.contains("Limite")==true)}
    @Test fun endpoint(){
        providers.values.filter{it.isNotBlank()}.forEach{validateEndpoint(it)}
        for(bad in listOf("http://x/chat/completions","https://a@b/chat/completions","https://a/chat/completions?k=x"))assertTrue(runCatching{validateEndpoint(bad)}.isFailure)
    }
    @Test fun continuation(){assertEquals(3,requestBody("OpenAI","sample","msg","partial",false).getJSONArray("messages").length())}
    @Test fun reasoning(){assertEquals("none",requestBody("NVIDIA","nvidia/nemotron-3.5-super-vl-120b-a12b","test","",false).getString("reasoning_effort"))}
}
