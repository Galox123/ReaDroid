package pt.readroid.studio
import org.json.*
import org.junit.Test
import org.junit.Assert.*
class FactsTest{
    val j=JSONObject("""{"sha256":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","name":"Demo","services":0,"providers":1,"receivers":1,"activities":["Main"],"permissions":[],"deep":{"classes":12240,"frameworks":["Compose"],"candidates":["MainActivity"]}}""")
    @Test fun noHallucination(){
        val r=verifiedPlan(j,Answer("1 serviço e 12240 ecrãs",false,"stop"))
        assertTrue(r.body.contains("Serviços · 0") && r.body.contains("Possíveis ecrãs por nome · 1"))
        assertEquals("fallback",r.reason)
    }
    @Test fun rejectService(){assertEquals("fallback",verifiedPlan(j,Answer("""{"tests":["SERVICE"]}""",false,"stop")).reason)}
    @Test fun allowed(){assertEquals("validated",verifiedPlan(j,Answer("""{"tests":["COMPOSE"]}""",false,"stop")).reason)}
    @Test fun excludePrivateNotes(){
        j.put("notes","privateNote");assertFalse(projectFiles(j).values.any{it.contains("privateNote")})
    }
}
