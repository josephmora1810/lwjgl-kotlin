package compose.project.engine

class Window(
    title: String,
    opts: WindowOptions,
    private val resizeFunc : () -> Unit
) {
    val windowHandle : Long = 0L
    var height : Int = 0
        private set
    var width : Int = 0
        private set




    data class WindowOptions(
        var compatibleProfile : Boolean = false,
        var fps : Int = 0,
        var height : Int = 0,
        var width : Int = 0,
        var ups : Int = Engine.TARGET_UPS,
    )
}