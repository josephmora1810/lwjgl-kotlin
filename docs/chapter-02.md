# Capítulo 02 - El bucle del juego

En este capítulo comenzaremos a desarrollar nuestro motor de juegos creando el bucle del juego (game loop). El bucle del juego es el componente central de todo juego. Básicamente es un bucle infinito encargado de gestionar periódicamente la entrada del usuario, actualizar el estado del juego y renderizar en la pantalla.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-02).

## Fundamentos

El siguiente fragmento muestra la estructura de un bucle del juego:

```kotlin
while (keepOnRunning) {
    input()
    update()
    render()
}
```

El método `input` es responsable de gestionar la entrada del usuario (pulsaciones de teclas, movimientos del ratón, etc.). El método `update` es responsable de actualizar el estado del juego (posiciones de enemigos, IA, etc.). Finalmente, el método `render` es responsable de renderizar los gráficos del juego con OpenGL. Entonces, ¿eso es todo? ¿Ya terminamos con los bucles del juego? Bueno, todavía no. El fragmento anterior tiene muchos inconvenientes. En primer lugar, la velocidad a la que se ejecuta el bucle del juego será diferente según la máquina en la que se ejecute. Si la máquina es lo suficientemente rápida, el usuario ni siquiera podrá ver lo que ocurre en el juego. Además, ese bucle del juego consumirá todos los recursos de la máquina.

En primer lugar, es conveniente controlar por separado el periodo con el que se actualiza el estado del juego y el periodo con el que se renderiza el juego en la pantalla. ¿Por qué hacemos esto? Bueno, actualizar el estado del juego a una tasa constante es más importante, especialmente si usamos algún motor de físicas. Por el contrario, si nuestro renderizado no se completa a tiempo, no tiene sentido renderizar fotogramas antiguos mientras procesamos nuestro bucle del juego. Tenemos la flexibilidad de omitir algunos fotogramas.

## Implementación

Antes de examinar el bucle del juego, creemos las clases de soporte que formarán el núcleo del motor. Primero crearemos una interfaz que encapsulará la lógica del juego. Al hacerlo, lograremos que nuestro motor de juegos sea reutilizable a lo largo de los distintos capítulos. Esta interfaz tendrá métodos para inicializar los recursos del juego (`init`), gestionar la entrada del usuario (`input`), actualizar el estado del juego (`update`) y liberar los recursos (`cleanup`).

```kotlin
package org.lwjglb.engine

import org.lwjglb.engine.graph.Render
import org.lwjglb.engine.scene.Scene

interface IAppLogic {

    fun cleanup()

    fun init(window: Window, scene: Scene, render: Render)

    fun input(window: Window, scene: Scene, diffTimeMillis: Long)

    fun update(window: Window, scene: Scene, diffTimeMillis: Long)
}
```

Como puedes ver, hay instancias de algunas clases que aún no hemos definido (`Window`, `Scene` y `Render`) y un parámetro llamado `diffTimeMillis` que almacena los milisegundos transcurridos entre invocaciones de esos métodos.

Comencemos con la clase `Window`. Encapsularemos en esta clase todas las invocaciones a la biblioteca GLFW para crear y gestionar una ventana, y su estructura es la siguiente:

```kotlin
package org.lwjglb.engine

import org.lwjgl.glfw.Callbacks.glfwFreeCallbacks
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.glfw.GLFWErrorCallback
import org.lwjgl.opengl.GL11.*
import org.lwjgl.system.MemoryUtil
import org.lwjgl.system.MemoryUtil.NULL
import org.tinylog.Logger

class Window(title: String, opts: WindowOptions, private val resizeFunc: () -> Unit) {

    private val windowHandle: Long
    private var height: Int = 0
    private var width: Int = 0
    ...
    ...
    class WindowOptions(
        var compatibleProfile: Boolean = false,
        var fps: Int = 0,
        var height: Int = 0,
        var ups: Int = Engine.TARGET_UPS,
        var width: Int = 0
    )
}
```

Como puedes ver, define algunos atributos para almacenar el manejador (handle) de la ventana, su ancho y alto, y una función de callback que se invocará cada vez que se redimensione la ventana. También define una clase interna para configurar algunas opciones que controlan la creación de la ventana:

* `compatibleProfile`: Controla si queremos usar funciones antiguas de versiones anteriores (funciones obsoletas) o no.
* `fps`: Define los fotogramas por segundo (FPS) objetivo. Si tiene un valor menor o igual que cero, significa que no queremos fijar unos FPS objetivo concretos, sino utilizar la tasa de refresco del monitor como FPS objetivo. Para ello usaremos v-sync (es decir, el número de actualizaciones de pantalla a esperar desde que se llama a `glfwSwapBuffers` antes de intercambiar los búferes y retornar).
* `height`: Altura deseada de la ventana.
* `width`: Ancho deseado de la ventana.
* `ups`: Define el número objetivo de actualizaciones por segundo (inicializado a un valor por defecto).

Examinemos la inicialización en el constructor de la clase `Window`:

```kotlin
class Window(title: String, opts: WindowOptions, private val resizeFunc: () -> Unit) {
    ...
    init {
        if (!glfwInit()) {
            throw IllegalStateException("Unable to initialize GLFW")
        }

        glfwDefaultWindowHints()
        glfwWindowHint(GLFW_VISIBLE, GL_FALSE)
        glfwWindowHint(GLFW_RESIZABLE, GL_TRUE)

        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3)
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2)
        if (opts.compatibleProfile) {
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_COMPAT_PROFILE)
        } else {
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE)
            glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GL_TRUE)
        }

        if (opts.width > 0 && opts.height > 0) {
            this.width = opts.width
            this.height = opts.height
        } else {
            glfwWindowHint(GLFW_MAXIMIZED, GLFW_TRUE)
            val vidMode = glfwGetVideoMode(glfwGetPrimaryMonitor())!!
            width = vidMode.width()
            height = vidMode.height()
        }

        windowHandle = glfwCreateWindow(width, height, title, NULL, NULL)
        if (windowHandle == NULL) {
            throw RuntimeException("Failed to create the GLFW window")
        }

        glfwSetFramebufferSizeCallback(windowHandle) { _, w, h -> resized(w, h) }

        glfwSetErrorCallback { errorCode, msgPtr ->
            Logger.error("Error code [{}], msg [{}]", errorCode, MemoryUtil.memUTF8(msgPtr))
        }

        glfwSetKeyCallback(windowHandle) { _, key, _, action, _ ->
            keyCallBack(key, action)
        }

        glfwMakeContextCurrent(windowHandle)

        if (opts.fps > 0) {
            glfwSwapInterval(0)
        } else {
            glfwSwapInterval(1)
        }

        glfwShowWindow(windowHandle)

        val arrWidth = IntArray(1)
        val arrHeight = IntArray(1)
        glfwGetFramebufferSize(windowHandle, arrWidth, arrHeight)
        width = arrWidth[0]
        height = arrHeight[0]
    }
    ...
    fun keyCallBack(key: Int, action: Int) {
        if (key == GLFW_KEY_ESCAPE && action == GLFW_RELEASE) {
            glfwSetWindowShouldClose(windowHandle, true) // Lo detectaremos en el bucle de renderizado
        }
    }
    ...
}
```

Comenzamos configurando algunos hints de ventana para ocultarla y hacerla redimensionable. Después de eso, establecemos la versión de OpenGL y configuramos el perfil core o compatible según las opciones de la ventana. Luego, si no hemos establecido un ancho y alto preferidos, obtenemos las dimensiones del monitor principal para fijar el tamaño de la ventana. A continuación creamos la ventana llamando a `glfwCreateWindow` y registramos algunos callbacks para cuando la ventana se redimensiona o para detectar el cierre de la ventana (cuando se pulsa la tecla `ESC`). Si queremos establecer manualmente unos FPS objetivo, invocamos `glfwSwapInterval(0)` para desactivar v-sync y, finalmente, mostramos la ventana y obtenemos el tamaño del framebuffer (la porción de la ventana usada para renderizar).

El resto de los métodos de la clase `Window` sirven para liberar recursos, el callback de redimensionado, algunos getters para el tamaño de la ventana y métodos para procesar eventos y comprobar si la ventana debe cerrarse.

```kotlin
class Window(title: String, opts: WindowOptions, private val resizeFunc: () -> Unit) {
    ...
    fun cleanup() {
        glfwFreeCallbacks(windowHandle)
        glfwDestroyWindow(windowHandle)
        glfwTerminate()
        val callback: GLFWErrorCallback? = glfwSetErrorCallback(null)
        callback?.free()
    }

    fun getHeight(): Int = height

    fun getWidth(): Int = width

    fun getWindowHandle(): Long = windowHandle

    fun isKeyPressed(keyCode: Int): Boolean {
        return glfwGetKey(windowHandle, keyCode) == GLFW_PRESS
    }

    fun pollEvents() {
        glfwPollEvents()
    }

    protected fun resized(width: Int, height: Int) {
        this.width = width
        this.height = height
        try {
            resizeFunc()
        } catch (excp: Exception) {
            Logger.error("Error calling resize callback", excp)
        }
    }

    fun update() {
        glfwSwapBuffers(windowHandle)
    }

    fun windowShouldClose(): Boolean {
        return glfwWindowShouldClose(windowHandle)
    }
    ...
}
```

La clase `Scene` contendrá los futuros elementos de la escena 3D (modelos, etc.). Por ahora es solo un marcador de posición vacío:

```kotlin
package org.lwjglb.engine.scene

class Scene {

    fun cleanup() {
        // Nada que hacer aquí todavía
    }
}
```

La clase `Render` es simplemente otro marcador de posición que limpia la pantalla:

```kotlin
package org.lwjglb.engine.graph

import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11.*
import org.lwjglb.engine.Window
import org.lwjglb.engine.scene.Scene

class Render {

    init {
        GL.createCapabilities()
    }

    fun cleanup() {
        // Nada que hacer aquí todavía
    }

    fun render(window: Window, scene: Scene) {
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
    }
}
```

Ahora podemos implementar el bucle del juego en una nueva clase llamada `Engine` que comienza así:

```kotlin
package org.lwjglb.engine

import org.lwjglb.engine.graph.Render
import org.lwjglb.engine.scene.Scene

class Engine(windowTitle: String, opts: Window.WindowOptions, private val appLogic: IAppLogic) {

    private val window: Window = Window(windowTitle, opts) { resize() }
    private val render: Render = Render()
    private var running: Boolean = true
    private val scene: Scene = Scene()
    private val targetFps: Int = opts.fps
    private val targetUps: Int = opts.ups

    init {
        appLogic.init(window, scene, render)
    }

    private fun cleanup() {
        appLogic.cleanup()
        render.cleanup()
        scene.cleanup()
        window.cleanup()
    }

    private fun resize() {
        // Nada que hacer aquí todavía
    }
    ...
    companion object {
        const val TARGET_UPS = 30
    }
}
```

La clase `Engine` recibe en el constructor el título de la ventana, las opciones de la ventana y una referencia a la implementación de la interfaz `IAppLogic`. En el constructor crea instancias de las clases `Window`, `Render` y `Scene`. El método `cleanup` simplemente invoca los métodos `cleanup` de las otras clases para liberar recursos. El bucle del juego se define en el método `run`, que tiene el siguiente aspecto:

```kotlin
class Engine(windowTitle: String, opts: Window.WindowOptions, private val appLogic: IAppLogic) {
    ...
    private fun run() {
        var initialTime = System.currentTimeMillis()
        val timeU = 1000.0f / targetUps
        val timeR = if (targetFps > 0) 1000.0f / targetFps else 0f
        var deltaUpdate = 0f
        var deltaFps = 0f

        var updateTime = initialTime
        while (running && !window.windowShouldClose()) {
            window.pollEvents()

            val now = System.currentTimeMillis()
            deltaUpdate += (now - initialTime) / timeU
            deltaFps += (now - initialTime) / timeR

            if (targetFps <= 0 || deltaFps >= 1) {
                appLogic.input(window, scene, now - initialTime)
            }

            if (deltaUpdate >= 1) {
                val diffTimeMillis = now - updateTime
                appLogic.update(window, scene, diffTimeMillis)
                updateTime = now
                deltaUpdate--
            }

            if (targetFps <= 0 || deltaFps >= 1) {
                render.render(window, scene)
                deltaFps--
                window.update()
            }
            initialTime = now
        }

        cleanup()
    }
    ...
}
```

El bucle comienza calculando dos parámetros: `timeU` y `timeR`, que controlan el tiempo máximo transcurrido entre actualizaciones (`timeU`) y llamadas de renderizado (`timeR`) en milisegundos. Si esos periodos se cumplen, necesitamos actualizar el estado del juego o renderizar. En este último caso, si los FPS objetivo se establecen en 0, dependeremos de la tasa de refresco de v-sync, así que simplemente establecemos el valor en `0`. El bucle comienza sondeando los eventos sobre la ventana (`pollEvents`), y después obtenemos el tiempo actual en milisegundos. Tras ello calculamos el tiempo transcurrido relativo a las llamadas de actualización y renderizado. Si hemos superado el tiempo máximo para renderizar (o confiamos en v-sync), procesamos la entrada del usuario llamando a `appLogic.input`. Si hemos superado el tiempo máximo entre actualizaciones, actualizamos el estado del juego llamando a `appLogic.update`. Si hemos superado el tiempo máximo para renderizar (o confiamos en v-sync), lanzamos la llamada de renderizado invocando `render.render`.

Al finalizar el bucle llamamos al método `cleanup` para liberar los recursos.

Finalmente, `Engine` se completa de esta manera:

```kotlin
class Engine(windowTitle: String, opts: Window.WindowOptions, private val appLogic: IAppLogic) {
    ...
    fun start() {
        running = true
        run()
    }

    fun stop() {
        running = false
    }
}
```

Una pequeña nota sobre hilos (threading). GLFW requiere ser inicializado desde el hilo principal. El sondeo de eventos también debe realizarse en ese hilo. Por lo tanto, en lugar de crear un hilo separado para el bucle del juego, que es lo que se suele ver habitualmente en los videojuegos, ejecutaremos todo desde el hilo principal. Por esta razón no creamos un nuevo `Thread` en el método `start`.

Por último, simplificamos la clase `Main` de esta forma:

```kotlin
package org.lwjglb.game

import org.lwjglb.engine.*
import org.lwjglb.engine.graph.Render
import org.lwjglb.engine.scene.Scene

class Main : IAppLogic {

    override fun cleanup() {
        // Nada que hacer todavía
    }

    override fun init(window: Window, scene: Scene, render: Render) {
        // Nada que hacer todavía
    }

    override fun input(window: Window, scene: Scene, diffTimeMillis: Long) {
        // Nada que hacer todavía
    }

    override fun update(window: Window, scene: Scene, diffTimeMillis: Long) {
        // Nada que hacer todavía
    }
}

fun main() {
    val main = Main()
    val gameEng = Engine("chapter-02", Window.WindowOptions(), main)
    gameEng.start()
}
```

Simplemente creamos la instancia de `Engine` y la iniciamos en la función `main`. La clase `Main` también implementa la interfaz `IAppLogic`, que por ahora está vacía.

[Siguiente capítulo](../chapter-03/chapter-03.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-02) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-02)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
