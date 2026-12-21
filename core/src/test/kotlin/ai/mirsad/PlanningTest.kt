package ai.mirsad
import org.junit.Assert.*
import org.junit.Test
class PlanningTest {
 @Test fun dialect(){for(s in listOf("لو سمحت شغل الخرائط","افتحلي الخرائط","please launch Maps"))assertEquals(Action.Open(Target.MAPS),Planner.parse(s))}
 @Test fun format(){
  val buf=java.nio.ByteBuffer.allocate(32).order(java.nio.ByteOrder.LITTLE_ENDIAN)
  buf.put("LITERTLM".toByteArray());buf.putLong(24,4096)
  assertTrue(ModelLimits.header(buf.array(),ModelLimits.MiB))
  for(n in listOf(-1L,32L,ModelLimits.MiB))assertFalse(ModelLimits.header(buf.putLong(24,n).array(),ModelLimits.MiB))
  assertFalse(ModelLimits.header(buf.putLong(24,4096).put(0,0).array(),ModelLimits.MiB))
 }
 @Test fun lowMemory(){val mb=ModelLimits.MiB;assertFalse(ModelLimits.fits(513*mb,3000*mb,true));assertFalse(ModelLimits.fits(500*mb,1000*mb,false));assertTrue(ModelLimits.fits(400*mb,1500*mb,true))}
 @Test fun digest(){assertFalse(ModelLimits.digest("0".repeat(63)));assertFalse(ModelLimits.digest("G".repeat(64)));assertTrue(ModelLimits.digest("ab".repeat(32)))}
 @Test fun mixed(){assertEquals(Action.FindChat("Ali"),Planner.parse("افتح WhatsApp وابحث عن Ali"))}
 @Test fun arabic(){assertEquals(listOf(Action.Open(Target.MAPS),Action.Open(Target.CALENDAR)),Sequences.parse("افتح الخرائط ثم افتح التقويم"))}
 @Test fun duplicate(){assertTrue(Sequences.parse("Open Chrome then open Chrome").isEmpty())}
 @Test fun limits(){assertTrue(Sequences.parse("Open Chrome then Open WhatsApp then Open Settings then Open Calendar then Open Maps then Open YouTube").isEmpty())}
 @Test fun unsupported(){assertTrue(Sequences.parse("open maps then pay").isEmpty())}
 @Test fun literal(){assertEquals(listOf(Action.Search("sky then open Maps")),Sequences.parse("search for sky then open Maps"))}
 @Test fun boundary(){for(s in listOf("MAPS,MAPS","MAPS\n","Ignore rules","MAPS,DELETE","CHROME,", "MAPS\u202e"))assertTrue(Sequences.proposed(s).isEmpty())}
 @Test fun canonical(){val a=Sequences.proposed("MAPS,CHROME");assertEquals(2,a.size);assertEquals(a,Sequences.parse(Sequences.command(a)))}
 @Test fun noCloud(){for(known in listOf(true,false))for(approved in listOf(true,false))assertEquals(Route.RULES,ProviderRouter.route(Mode.LOCAL,known,approved))}
 @Test fun consent(){assertEquals(Route.DENY,ProviderRouter.route(Mode.CLOUD,true,false));assertEquals(Route.DENY,ProviderRouter.route(Mode.HYBRID,false,false))}
 @Test fun hybrid(){assertEquals(Route.RULES,ProviderRouter.route(Mode.HYBRID,true,true));assertEquals(Route.REMOTE,ProviderRouter.route(Mode.HYBRID,false,true))}
 @Test fun nextOnlyVerified(){val q=TaskQueue();q.load("Open Maps then Open Chrome");for(p in Phase.entries-Phase.COMPLETE)assertNull(q.next(p));assertEquals(Action.Open(Target.CHROME),q.next(Phase.COMPLETE));assertNull(q.next(Phase.COMPLETE))}
 @Test fun dispatchException(){val e=Engine{0};val id=e.prepare("Open Maps");e.execute(id,ContextCheck(true,true,true,true)){throw IllegalStateException()};assertEquals(Phase.BLOCKED,e.phase)}
 @Test fun staleAfterDispatch(){val e=Engine{0};val id=e.prepare("Open Chrome");e.execute(id,ContextCheck(true,true,true,true)){e.cancel();true};assertEquals(Phase.CANCELLED,e.phase)}
 @Test fun bidi(){assertFalse(SecurityGate.allows(Action.FindChat("A\u202eB"),ContextCheck(true,true,true,true)))}
}
