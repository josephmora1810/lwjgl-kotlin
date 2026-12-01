# Capítulo 10 - GUI (Imgui)

[Dear ImGui](https://github.com/ocornut/imgui) es una biblioteca de interfaz de usuario que puede utilizar varios backends como OpenGL y Vulkan. La usaremos para mostrar controles de GUI o para desarrollar HUDs. Proporciona múltiples widgets y su aspecto y comportamiento son fácilmente personalizables.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-10).

## Integración de Imgui

Lo primero es añadir las dependencias de Maven del wrapper de Imgui para Java al archivo `pom.xml` del proyecto. Necesitamos añadir dependencias de tiempo de compilación y de tiempo de ejecución.

```xml
<dependency>
   <groupId>io.github.spair</groupId>
   <artifactId>imgui-java-binding</artifactId>
   <version>${imgui-java.version}</version>
</dependency>
<dependency>
    <groupId>io.github.spair</groupId>
    <artifactId>imgui-java-${native.target}</artifactId>
    <version>${imgui-java.version}</version>
    <scope>runtime</scope>
</dependency>
```

Con Imgui podemos renderizar ventanas, paneles, etc. como renderizamos cualquier otro modelo 3D, pero usando solo formas 2D. Definimos los controles que queremos usar e Imgui traduce eso a un conjunto de búferes de vértices que podemos renderizar usando shaders. Por esta razón se puede usar con cualquier backend.

Para cada vértice, Imgui define sus coordenadas (coordenadas 2D), las coordenadas de textura y el color asociado. Por lo tanto, necesitamos crear una nueva clase para modelar mallas de GUI y crear el VAO y VBO asociados. La clase, llamada `GuiMesh`, se define así:

```kotlin
package org.lwjglb.engine.graph

import imgui.ImDrawData
import org.lwjgl.opengl.GL15.*
import org.lwjgl.opengl.GL20.*
import org.lwjgl.opengl.GL30.*

class GuiMesh {

    val indicesVBO: Int
    val vaoId: Int
    val verticesVBO: Int

    init {
        vaoId = glGenVertexArrays()
        glBindVertexArray(vaoId)

        // Único VBO
        verticesVBO = glGenBuffers()
        glBindBuffer(GL_ARRAY_BUFFER, verticesVBO)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, ImDrawData.sizeOfImDrawVert(), 0L)
        glEnableVertexAttribArray(1)
        glVertexAttribPointer(1, 2, GL_FLOAT, false, ImDrawData.sizeOfImDrawVert(), 8L)
        glEnableVertexAttribArray(2)
        glVertexAttribPointer(2, 4, GL_UNSIGNED_BYTE, true, ImDrawData.sizeOfImDrawVert(), 16L)

        indicesVBO = glGenBuffers()

        glBindBuffer(GL_ARRAY_BUFFER, 0)
        glBindVertexArray(0)
    }

    fun cleanup() {
        glDeleteBuffers(indicesVBO)
        glDeleteBuffers(verticesVBO)
        glDeleteVertexArrays(vaoId)
    }
}
```

Como puedes ver, usamos un único VBO pero definimos varios atributos para las posiciones, las coordenadas de textura y el color. En este caso, no poblamos los búferes con datos; veremos más adelante cómo lo usaremos.

También necesitamos permitir que la aplicación cree controles de GUI y reaccione a la entrada del usuario. Para soportar esto, definiremos una nueva interfaz llamada `IGuiInstance` que se define así:

```kotlin
package org.lwjglb.engine

import org.lwjglb.engine.scene.Scene

interface IGuiInstance {
    fun drawGui()

    fun handleGuiInput(scene: Scene, window: Window): Boolean
}
```

El método `drawGui` se usará para construir la GUI; aquí es donde definiremos la ventana y los widgets que se usarán para construir las mallas de la GUI. Usaremos el método `handleGuiInput` para procesar eventos de entrada en la GUI. Devuelve un valor booleano para indicar si la entrada ha sido procesada por la GUI o no. Por ejemplo, si mostramos una ventana superpuesta puede que no nos interese seguir procesando pulsaciones de teclas en la lógica del juego. Puedes usar el valor de retorno para controlar eso. Almacenaremos la implementación específica de la interfaz `IGuiInstance` en la clase `Scene`.

```kotlin
class Scene {
    ...
    var guiInstance: IGuiInstance? = null
    ...
}
```

El siguiente paso será crear una nueva clase para renderizar nuestra GUI, que se llamará `GuiRender` y comienza así:

```kotlin
package org.lwjglb.engine.graph

import imgui.*
import imgui.type.ImInt
import org.joml.Vector2f
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.glfw.GLFWKeyCallback
import org.lwjgl.opengl.GL32.*
import org.lwjglb.engine.*
import org.lwjglb.engine.scene.Scene

class GuiRender(window: Window) {

    private lateinit var guiMesh: GuiMesh
    private var prevKeyCallBack: GLFWKeyCallback? = null
    private lateinit var scale: Vector2f
    private val shaderProgram: ShaderProgram
    private lateinit var texture: Texture
    private lateinit var uniformsMap: UniformsMap

    init {
        val shaderModuleDataList = listOf(
            ShaderProgram.ShaderModuleData("resources/shaders/gui.vert", GL_VERTEX_SHADER),
            ShaderProgram.ShaderModuleData("resources/shaders/gui.frag", GL_FRAGMENT_SHADER)
        )
        shaderProgram = ShaderProgram(shaderModuleDataList)
        createUniforms()
        createUIResources(window)
        setupKeyCallBack(window)
    }

    fun cleanup() {
        shaderProgram.cleanup()
        texture.cleanup()
        prevKeyCallBack?.free()
    }
    ...
}
```

Como puedes ver, la mayor parte de lo que hay aquí te resultará muy familiar; simplemente configuramos los shaders y los uniforms. Como necesitaremos configurar un callback de teclado personalizado para manejar los controles de entrada de texto de ImGui, necesitamos guardar una referencia al callback de teclado anterior en `prevKeyCallBack` para usarlo y liberarlo correctamente. Además de eso, hay un nuevo método llamado `createUIResources` que se define así:

```kotlin
class GuiRender {
    ...
    private fun createUIResources(window: Window) {
        ImGui.createContext()

        val imGuiIO = ImGui.getIO()
        imGuiIO.iniFilename = null
        imGuiIO.setDisplaySize(window.width.toFloat(), window.height.toFloat())

        val fontAtlas = ImGui.getIO().fonts
        val width = ImInt()
        val height = ImInt()
        val buf = fontAtlas.getTexDataAsRGBA32(width, height)
        texture = Texture(width.get(), height.get(), buf)

        guiMesh = GuiMesh()
    }
    ...
}
```

En el método anterior es donde configuramos Imgui: primero creamos un contexto (necesario para realizar cualquier operación) y configuramos el tamaño de visualización al tamaño de la ventana. Imgui almacena el estado en un archivo ini; como no queremos que el estado persista entre ejecuciones, debemos establecerlo en `null`. El siguiente paso es inicializar el atlas de fuentes y configurar una textura que se usará en los shaders para que podamos renderizar correctamente textos, etc. El paso final es crear la instancia de `GuiMesh`.

El método `createUniforms` simplemente crea un único uniforme de dos flotantes para la escala (veremos más adelante cómo se usará).

```kotlin
class GuiRender {
    ...
    private fun createUniforms() {
        uniformsMap = UniformsMap(shaderProgram.programId)
        uniformsMap.createUniform("scale")
        scale = Vector2f()
    }
    ...
}
```

El método `setupKeyCallBack` es necesario para procesar correctamente los eventos de teclado en Imgui y se define así:

```kotlin
class GuiRender {
    ...
    private fun setupKeyCallBack(window: Window) {
        prevKeyCallBack = glfwSetKeyCallback(window.windowHandle) { _, key, _, action, _ ->
            window.keyCallBack(key, action)
            val io = ImGui.getIO()
            if (!io.wantCaptureKeyboard) {
                return@glfwSetKeyCallback
            }
            if (action == GLFW_PRESS) {
                io.addKeyEvent(getImKey(key), true)
            } else if (action == GLFW_RELEASE) {
                io.addKeyEvent(getImKey(key), false)
            }
        }

        glfwSetCharCallback(window.windowHandle) { _, c ->
            val io = ImGui.getIO()
            if (!io.wantCaptureKeyboard) {
                return@glfwSetCharCallback
            }
            io.addInputCharacter(c)
        }
    }

    companion object {
        private fun getImKey(key: Int): Int {
            return when (key) {
                GLFW_KEY_TAB -> ImGuiKey.Tab
                GLFW_KEY_LEFT -> ImGuiKey.LeftArrow
                GLFW_KEY_RIGHT -> ImGuiKey.RightArrow
                GLFW_KEY_UP -> ImGuiKey.UpArrow
                GLFW_KEY_DOWN -> ImGuiKey.DownArrow
                GLFW_KEY_PAGE_UP -> ImGuiKey.PageUp
                GLFW_KEY_PAGE_DOWN -> ImGuiKey.PageDown
                GLFW_KEY_HOME -> ImGuiKey.Home
                GLFW_KEY_END -> ImGuiKey.End
                GLFW_KEY_INSERT -> ImGuiKey.Insert
                GLFW_KEY_DELETE -> ImGuiKey.Delete
                GLFW_KEY_BACKSPACE -> ImGuiKey.Backspace
                GLFW_KEY_SPACE -> ImGuiKey.Space
                GLFW_KEY_ENTER -> ImGuiKey.Enter
                GLFW_KEY_ESCAPE -> ImGuiKey.Escape
                GLFW_KEY_APOSTROPHE -> ImGuiKey.Apostrophe
                GLFW_KEY_COMMA -> ImGuiKey.Comma
                GLFW_KEY_MINUS -> ImGuiKey.Minus
                GLFW_KEY_PERIOD -> ImGuiKey.Period
                GLFW_KEY_SLASH -> ImGuiKey.Slash
                GLFW_KEY_SEMICOLON -> ImGuiKey.Semicolon
                GLFW_KEY_EQUAL -> ImGuiKey.Equal
                GLFW_KEY_LEFT_BRACKET -> ImGuiKey.LeftBracket
                GLFW_KEY_BACKSLASH -> ImGuiKey.Backslash
                GLFW_KEY_RIGHT_BRACKET -> ImGuiKey.RightBracket
                GLFW_KEY_GRAVE_ACCENT -> ImGuiKey.GraveAccent
                GLFW_KEY_CAPS_LOCK -> ImGuiKey.CapsLock
                GLFW_KEY_SCROLL_LOCK -> ImGuiKey.ScrollLock
                GLFW_KEY_NUM_LOCK -> ImGuiKey.NumLock
                GLFW_KEY_PRINT_SCREEN -> ImGuiKey.PrintScreen
                GLFW_KEY_PAUSE -> ImGuiKey.Pause
                GLFW_KEY_KP_0 -> ImGuiKey.Keypad0
                GLFW_KEY_KP_1 -> ImGuiKey.Keypad1
                GLFW_KEY_KP_2 -> ImGuiKey.Keypad2
                GLFW_KEY_KP_3 -> ImGuiKey.Keypad3
                GLFW_KEY_KP_4 -> ImGuiKey.Keypad4
                GLFW_KEY_KP_5 -> ImGuiKey.Keypad5
                GLFW_KEY_KP_6 -> ImGuiKey.Keypad6
                GLFW_KEY_KP_7 -> ImGuiKey.Keypad7
                GLFW_KEY_KP_8 -> ImGuiKey.Keypad8
                GLFW_KEY_KP_9 -> ImGuiKey.Keypad9
                GLFW_KEY_KP_DECIMAL -> ImGuiKey.KeypadDecimal
                GLFW_KEY_KP_DIVIDE -> ImGuiKey.KeypadDivide
                GLFW_KEY_KP_MULTIPLY -> ImGuiKey.KeypadMultiply
                GLFW_KEY_KP_SUBTRACT -> ImGuiKey.KeypadSubtract
                GLFW_KEY_KP_ADD -> ImGuiKey.KeypadAdd
                GLFW_KEY_KP_ENTER -> ImGuiKey.KeypadEnter
                GLFW_KEY_KP_EQUAL -> ImGuiKey.KeypadEqual
                GLFW_KEY_LEFT_SHIFT -> ImGuiKey.LeftShift
                GLFW_KEY_LEFT_CONTROL -> ImGuiKey.LeftCtrl
                GLFW_KEY_LEFT_ALT -> ImGuiKey.LeftAlt
                GLFW_KEY_LEFT_SUPER -> ImGuiKey.LeftSuper
                GLFW_KEY_RIGHT_SHIFT -> ImGuiKey.RightShift
                GLFW_KEY_RIGHT_CONTROL -> ImGuiKey.RightCtrl
                GLFW_KEY_RIGHT_ALT -> ImGuiKey.RightAlt
                GLFW_KEY_RIGHT_SUPER -> ImGuiKey.RightSuper
                GLFW_KEY_MENU -> ImGuiKey.Menu
                GLFW_KEY_0 -> ImGuiKey._0
                GLFW_KEY_1 -> ImGuiKey._1
                GLFW_KEY_2 -> ImGuiKey._2
                GLFW_KEY_3 -> ImGuiKey._3
                GLFW_KEY_4 -> ImGuiKey._4
                GLFW_KEY_5 -> ImGuiKey._5
                GLFW_KEY_6 -> ImGuiKey._6
                GLFW_KEY_7 -> ImGuiKey._7
                GLFW_KEY_8 -> ImGuiKey._8
                GLFW_KEY_9 -> ImGuiKey._9
                GLFW_KEY_A -> ImGuiKey.A
                GLFW_KEY_B -> ImGuiKey.B
                GLFW_KEY_C -> ImGuiKey.C
                GLFW_KEY_D -> ImGuiKey.D
                GLFW_KEY_E -> ImGuiKey.E
                GLFW_KEY_F -> ImGuiKey.F
                GLFW_KEY_G -> ImGuiKey.G
                GLFW_KEY_H -> ImGuiKey.H
                GLFW_KEY_I -> ImGuiKey.I
                GLFW_KEY_J -> ImGuiKey.J
                GLFW_KEY_K -> ImGuiKey.K
                GLFW_KEY_L -> ImGuiKey.L
                GLFW_KEY_M -> ImGuiKey.M
                GLFW_KEY_N -> ImGuiKey.N
                GLFW_KEY_O -> ImGuiKey.O
                GLFW_KEY_P -> ImGuiKey.P
                GLFW_KEY_Q -> ImGuiKey.Q
                GLFW_KEY_R -> ImGuiKey.R
                GLFW_KEY_S -> ImGuiKey.S
                GLFW_KEY_T -> ImGuiKey.T
                GLFW_KEY_U -> ImGuiKey.U
                GLFW_KEY_V -> ImGuiKey.V
                GLFW_KEY_W -> ImGuiKey.W
                GLFW_KEY_X -> ImGuiKey.X
                GLFW_KEY_Y -> ImGuiKey.Y
                GLFW_KEY_Z -> ImGuiKey.Z
                GLFW_KEY_F1 -> ImGuiKey.F1
                GLFW_KEY_F2 -> ImGuiKey.F2
                GLFW_KEY_F3 -> ImGuiKey.F3
                GLFW_KEY_F4 -> ImGuiKey.F4
                GLFW_KEY_F5 -> ImGuiKey.F5
                GLFW_KEY_F6 -> ImGuiKey.F6
                GLFW_KEY_F7 -> ImGuiKey.F7
                GLFW_KEY_F8 -> ImGuiKey.F8
                GLFW_KEY_F9 -> ImGuiKey.F9
                GLFW_KEY_F10 -> ImGuiKey.F10
                GLFW_KEY_F11 -> ImGuiKey.F11
                GLFW_KEY_F12 -> ImGuiKey.F12
                else -> ImGuiKey.None
            }
        }
    }
    ...
}
```

Primero necesitamos configurar un callback de teclado de GLFW que llama primero al callback de teclado de `Window` para manejar los eventos de teclas y traducir los códigos de teclas de GLFW a los de Imgui. Al establecer un callback obtenemos una referencia al establecido previamente para poder encadenarlos. En este caso lo invocaremos si el evento de tecla no es manejado por ImGui. No estamos usando callbacks de caracteres en otras partes del código, pero si lo haces, recuerda aplicar también ese esquema de encadenamiento. Después de eso, configuramos el estado de Imgui según los eventos de tecla presionada o liberada. Finalmente, necesitamos configurar un callback de caracteres para que los widgets de entrada de texto puedan procesar esos eventos.

Veamos ahora el método `render`:

```kotlin
class GuiRender {
    ...
    fun render(scene: Scene) {
        val guiInstance = scene.guiInstance ?: return
        guiInstance.drawGui()

        shaderProgram.bind()

        glEnable(GL_BLEND)
        glBlendEquation(GL_FUNC_ADD)
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        glDisable(GL_DEPTH_TEST)
        glDisable(GL_CULL_FACE)

        glBindVertexArray(guiMesh.vaoId)

        glBindBuffer(GL_ARRAY_BUFFER, guiMesh.verticesVBO)
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, guiMesh.indicesVBO)

        val io = ImGui.getIO()
        scale.x = 2.0f / io.displaySizeX
        scale.y = -2.0f / io.displaySizeY
        uniformsMap.setUniform("scale", scale)

        val drawData = ImGui.getDrawData()
        val numLists = drawData.cmdListsCount
        for (i in 0 until numLists) {
            glBufferData(GL_ARRAY_BUFFER, drawData.getCmdListVtxBufferData(i), GL_STREAM_DRAW)
            glBufferData(GL_ELEMENT_ARRAY_BUFFER, drawData.getCmdListIdxBufferData(i), GL_STREAM_DRAW)

            val numCmds = drawData.getCmdListCmdBufferSize(i)
            for (j in 0 until numCmds) {
                val elemCount = drawData.getCmdListCmdBufferElemCount(i, j)
                val idxBufferOffset = drawData.getCmdListCmdBufferIdxOffset(i, j)
                val indices = (idxBufferOffset * ImDrawData.sizeOfImDrawIdx()).toLong()

                texture.bind()
                glDrawElements(GL_TRIANGLES, elemCount, GL_UNSIGNED_SHORT, indices)
            }
        }

        glEnable(GL_DEPTH_TEST)
        glEnable(GL_CULL_FACE)
        glDisable(GL_BLEND)
    }
    ...
}
```

Lo primero que hacemos es comprobar si hemos configurado una implementación de la interfaz `IGuiInstance`. Si no hay ninguna instancia, simplemente retornamos; no hay necesidad de renderizar nada. Después de eso llamamos al método `drawGui`. Es decir, en cada llamada a `render` invocamos ese método para que Imgui pueda actualizar su estado y generar los datos de vértices adecuados. Tras enlazar el shader, primero habilitamos la mezcla (blending), lo que nos permitirá usar transparencias. Solo con habilitar el blending, las transparencias todavía no se mostrarán. También debemos indicar a OpenGL cómo se aplicará la mezcla. Esto se hace mediante la función `glBlendFunc`. Puedes consultar una excelente explicación sobre los detalles de las diferentes funciones que se pueden aplicar [aquí](https://learnopengl.com/Advanced-OpenGL/Blending).

Después de eso, necesitamos deshabilitar las pruebas de profundidad (depth testing) y el descartado de caras (face culling) para que Imgui funcione correctamente. Luego, enlazamos la malla de la GUI, que define la estructura de los datos, y enlazamos los búferes de datos e índices. Imgui usa coordenadas de pantalla para generar los datos de los vértices; es decir, los valores de `x` cubren el rango `[0, ancho de pantalla]` y los valores de `y` cubren el rango `[0, alto de pantalla]`. Usaremos el uniforme `scale` para mapear desde ese sistema de coordenadas al rango `[-1, 1]` del espacio de recorte (clip space) de OpenGL.

Después de eso, recuperamos los datos generados por Imgui para renderizar la GUI. Imgui primero organiza los datos en lo que llaman listas de comandos (command lists). Cada lista de comandos tiene un búfer donde almacena los datos de vértices e índices, así que primero volcamos los datos a la GPU llamando a `glBufferData`. Cada lista de comandos define también un conjunto de comandos que usaremos para generar las llamadas de dibujo. Cada comando almacena el número de elementos que se van a dibujar y el desplazamiento (offset) que se aplicará al búfer en la lista de comandos. Cuando hayamos dibujado todos los elementos podemos volver a habilitar la prueba de profundidad.

Finalmente, necesitamos añadir un método `resize` que se llamará cada vez que se redimensione la ventana para ajustar el tamaño de visualización de Imgui.

```kotlin
class GuiRender {
    ...
    fun resize(width: Int, height: Int) {
        val imGuiIO = ImGui.getIO()
        imGuiIO.setDisplaySize(width.toFloat(), height.toFloat())
    }
}
```

También necesitamos actualizar la clase `UniformsMap` para añadir soporte para vectores 2D:

```kotlin
class UniformsMap {
    ...
    fun setUniform(uniformName: String, value: Vector2f) {
        glUniform2f(getUniformLocation(uniformName), value.x, value.y)
    }
}
```

El shader de vértices usado para renderizar la GUI es bastante simple (`gui.vert`): simplemente transformamos las coordenadas para que estén en el rango `[-1, 1]` y emitimos las coordenadas de textura y el color para que puedan usarse en el shader de fragmentos:

```glsl
#version 330

layout (location=0) in vec2 inPos;
layout (location=1) in vec2 inTextCoords;
layout (location=2) in vec4 inColor;

out vec2 frgTextCoords;
out vec4 frgColor;

uniform vec2 scale;

void main()
{
    frgTextCoords = inTextCoords;
    frgColor = inColor;
    gl_Position = vec4(inPos * scale + vec2(-1.0, 1.0), 0.0, 1.0);
}
```

En el shader de fragmentos (`gui.frag`) simplemente emitimos la combinación del color del vértice y el color de la textura asociado a sus coordenadas de textura:

```glsl
#version 330

in vec2 frgTextCoords;
in vec4 frgColor;

uniform sampler2D txtSampler;

out vec4 outColor;

void main()
{
    outColor = frgColor  * texture(txtSampler, frgTextCoords);
}
```

## Juntándolo todo

Ahora necesitamos unir todas las piezas anteriores para renderizar la GUI. Empezaremos usando la nueva clase `GuiRender` dentro de la clase `Render`.

```kotlin
class Render(window: Window) {
    ...
    private val guiRender: GuiRender
    ...
    init {
        ...
        guiRender = GuiRender(window)
    }

    fun cleanup() {
        ...
        guiRender.cleanup()
    }

    fun render(window: Window, scene: Scene) {
        ...
        guiRender.render(scene)
    }

    fun resize(width: Int, height: Int) {
        guiRender.resize(width, height)
    }
}
```

También necesitamos modificar la clase `Engine` para incluir `IGuiInstance` en el bucle de actualización y usar su valor de retorno para indicar si la entrada ha sido consumida o no.

```kotlin
class Engine(windowTitle: String, opts: Window.WindowOptions, private val appLogic: IAppLogic) {
    ...
    init {
        ...
        render = Render(window)
        ...
    }
    ...
    private fun resize() {
        val width = window.width
        val height = window.height
        scene.resize(width, height)
        render.resize(width, height)
    }

    private fun run() {
        ...
        val iGuiInstance = scene.guiInstance
        while (running && !window.windowShouldClose()) {
            ...
            if (targetFps <= 0 || deltaFps >= 1) {
                window.mouseInput.input()
                val inputConsumed = iGuiInstance != null && iGuiInstance.handleGuiInput(scene, window)
                appLogic.input(window, scene, now - initialTime, inputConsumed)
            }
            ...
        }
        ...
    }
    ...
}
```

También necesitamos actualizar la interfaz `IAppLogic` para usar el valor de retorno de entrada consumida.

```kotlin
interface IAppLogic {
    ...
    fun input(window: Window, scene: Scene, diffTimeMillis: Long, inputConsumed: Boolean)
    ...
}
```

Y finalmente, implementaremos `IGuiInstance` en la clase `Main`:

```kotlin
class Main : IAppLogic, IGuiInstance {
    ...
    override fun drawGui() {
        ImGui.newFrame()
        ImGui.setNextWindowPos(0f, 0f, ImGuiCond.Always)
        ImGui.showDemoWindow()
        ImGui.endFrame()
        ImGui.render()
    }

    override fun handleGuiInput(scene: Scene, window: Window): Boolean {
        val imGuiIO = ImGui.getIO()
        val mouseInput = window.mouseInput
        val mousePos = mouseInput.currentPos
        imGuiIO.addMousePosEvent(mousePos.x, mousePos.y)
        imGuiIO.addMouseButtonEvent(0, mouseInput.isLeftButtonPressed)
        imGuiIO.addMouseButtonEvent(1, mouseInput.isRightButtonPressed)

        return imGuiIO.wantCaptureMouse || imGuiIO.wantCaptureKeyboard
    }
    ...
    override fun input(window: Window, scene: Scene, diffTimeMillis: Long, inputConsumed: Boolean) {
        if (inputConsumed) {
            return
        }
        ...
    }
}

fun main() {
    ...
    val gameEng = Engine("chapter-10", Window.WindowOptions(), main)
    ...
}
```

En el método `drawGui` simplemente configuramos un nuevo frame, la posición de la ventana e invocamos `showDemoWindow` para generar la ventana de demostración de Imgui. Después de finalizar el frame, es muy importante llamar a `render`; esto es lo que generará el conjunto de comandos sobre la estructura de GUI definida previamente. El método `handleGuiInput` primero obtiene la posición del ratón y actualiza la clase IO de Imgui con esa información y el estado de los botones del ratón. También devolvemos un booleano que indica si la entrada ha sido capturada por Imgui. Finalmente, solo necesitamos actualizar el método `input` para recibir ese indicador. En este caso específico, si la entrada ya ha sido consumida por la GUI, simplemente retornamos.

Con todos esos cambios podrás ver la ventana de demostración de Imgui superpuesta sobre el cubo giratorio. Puedes interactuar con los diferentes métodos y paneles para hacerte una idea de las capacidades de Imgui.

![Ventana de demostración](assets/demo.png)

[Siguiente capítulo](../chapter-11/chapter-11.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-10) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-10)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
