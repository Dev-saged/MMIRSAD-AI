package ai.mirsad
import org.junit.Assert.*
import org.junit.Test
class BoundaryTest {
 @Test fun preferencesHaveDistinctKeys(){assertEquals(5,setOf(assistant.name,wake.name,language.name,history.name,saveLog.name).size)}
 @Test fun destinationsAreExplicit(){assertEquals(Target.WHATSAPP,Planner.parse("search whatsapp for test")?.destination);assertEquals(Target.CHROME,Planner.parse("search for test")?.destination)}
}
