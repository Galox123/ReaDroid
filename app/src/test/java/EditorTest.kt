package pt.readroid.studio
import org.junit.Test
import org.junit.Assert.*
class EditorTest{
    @Test fun accept(){assertEquals(Change("Livro","A","B"),proposal(Answer("""{"label":"Livro","from":"A","to":"B"}""",false,"stop")))}
    @Test fun reject(){for(body in listOf("{}","""{"label":"X","code":"unexpected"}""","""{"label":"X","from":"a"}"""))assertTrue(runCatching{proposal(Answer(body,false,"stop"))}.isFailure)}
    @Test fun partial(){assertTrue(runCatching{proposal(Answer("""{"label":"X"}""",true,"length"))}.isFailure)}
}
