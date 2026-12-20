package ai.mirsad
import org.junit.Assert.*
import org.junit.Test
class EngineTest {
 private var time=0L
 private val e=Engine { time }
 private val ok=ContextCheck(true,true,true,true)
 private val id=e.prepare("افتح واتساب")
 @Test fun languages(){assertEquals(e.plan,Planner.parse("Open WhatsApp"));assertEquals(Action.Search("قطط"),Planner.parse("ابحث عن قطط"))}
 @Test fun rejects(){for(s in listOf("افتح واتساب وأرسل","delete","open com.bad","pay","search for a\nb"))assertNull(Planner.parse(s))}
 @Test fun dryRun(){assertEquals(Phase.PLAN,e.phase)}
 @Test fun cancel(){e.cancel();e.execute(id,ok){error("stale")};e.verify(id,"com.whatsapp",true);assertEquals(Phase.CANCELLED,e.phase)}
 @Test fun superseded(){e.prepare("Open Maps");e.execute(id,ok){error("stale")}}
 @Test fun consent(){assertFalse(SecurityGate.allows(Action.Search("hello"),ok.copy(confirmed=false)))}
 @Test fun scope(){for(c in listOf(ok.copy(foreground=false),ok.copy(unlocked=false),ok.copy(available=false)))assertFalse(SecurityGate.allows(e.plan!!,c))}
 @Test fun singleDispatch(){e.execute(id,ok){true};e.execute(id,ok){error("duplicate")};assertEquals(Phase.VERIFY,e.phase);e.verify(id,null,true);assertEquals(Phase.RECOVER,e.phase);e.verify(id,"com.whatsapp",true);assertEquals(Phase.COMPLETE,e.phase)}
 @Test fun mismatch(){e.execute(id,ok){true};e.verify(id,"com.other",true);assertEquals(Phase.UNVERIFIED,e.phase)}
 @Test fun deadline(){e.execute(id,ok){true};time=5001;e.verify(id,"com.whatsapp",true);assertEquals(Phase.UNVERIFIED,e.phase)}
 @Test fun noSearchAssumption(){val n=e.prepare("search for sky");e.execute(n,ok){true};e.verify(n,Target.CHROME.pkg,true);assertEquals(Phase.UNVERIFIED,e.phase)}
 @Test fun bounded(){e.execute(id,ok){true};repeat(12){e.verify(id,null,true)};assertEquals(Phase.UNVERIFIED,e.phase)}
 private val wa=Target.WHATSAPP.pkg
 private fun chat():Long {val n=e.prepare("افتح واتساب وابحث عن مثال");e.execute(n,ok){true};return n}
 @Test fun fieldVerifiedOnly(){val n=chat();val sent=mutableListOf<Step>();for(v in listOf(Evidence.BUTTON,Evidence.BUTTON,Evidence.EMPTY,Evidence.MATCH))e.verify(n,wa,true,Snapshot(wa,1,v)){s,_->sent.add(s)};assertEquals(listOf(Step.OPEN_SEARCH,Step.FILL_SEARCH),sent);assertEquals(Phase.FIELD_VERIFIED,e.phase)}
 @Test fun switchedWindow(){val n=chat();e.verify(n,wa,true,Snapshot(wa,1,Evidence.BUTTON)){_,_->true};e.verify(n,wa,true,Snapshot(wa,2,Evidence.EMPTY)){_,_->error("wrong window")};assertEquals(Phase.UNVERIFIED,e.phase)}
 @Test fun occupied(){val n=chat();e.verify(n,wa,true,Snapshot(wa,1,Evidence.CONFLICT)){_,_->error("occupied")};assertEquals(Phase.UNVERIFIED,e.phase)}
 @Test fun chatConsent(){assertFalse(SecurityGate.allows(Action.FindChat("test"),ok.copy(confirmed=false)))}
 @Test fun stoppedBetweenSteps(){val n=chat();e.verify(n,wa,true,Snapshot(wa,1,Evidence.BUTTON)){_,_->true};e.cancel();e.verify(n,wa,true,Snapshot(wa,1,Evidence.EMPTY)){_,_->error("cancelled")};assertEquals(Phase.CANCELLED,e.phase)}
}
