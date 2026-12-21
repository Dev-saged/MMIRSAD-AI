package ai.mirsad.tools

/** حدث مسجّل أثناء «علّمني»: وصف بنيوي للعنصر فقط، ولا إحداثيات ولا محتوى حقول سرية. */
sealed interface DemoEvent {
 data class AppOpened(val pkg: String) : DemoEvent
 data class Clicked(val text: String, val desc: String, val resourceId: String?, val className: String, val long: Boolean = false) : DemoEvent
 data class Typed(val hint: String, val resourceId: String?, val value: String, val password: Boolean) : DemoEvent
 data class Scrolled(val down: Boolean) : DemoEvent
}
