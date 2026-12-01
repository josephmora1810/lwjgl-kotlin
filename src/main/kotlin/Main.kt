package compose.project

import org.lwjgl.Version
import org.lwjgl.glfw.Callbacks.glfwFreeCallbacks
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.glfw.GLFWErrorCallback
import org.lwjgl.glfw.GLFWVidMode
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11.*
import org.lwjgl.system.MemoryStack.stackPush
import org.lwjgl.system.MemoryUtil.NULL
import java.nio.IntBuffer

/**
 * Ejemplo del Capítulo 1 de "3D Game Development with LWJGL 3" adaptado a Kotlin.
 * Crea una ventana con GLFW, inicializa un contexto OpenGL y pinta el fondo de color rojo.
 */
class HelloWorld {

    // Identificador (handle) de la ventana nativa creada por GLFW.
    // En C sería un puntero GLFWwindow*; en LWJGL se representa como un Long (0L / NULL si no existe).
    private var window: Long = 0L

    /**
     * Punto de flujo principal de la aplicación:
     * inicializa la ventana/OpenGL, ejecuta el bucle de renderizado y libera recursos al salir.
     */
    fun run() {
        println("Hello LWJGL ${Version.getVersion()}!")

        init()
        loop()

        // Liberar los callbacks registrados en la ventana y destruir la ventana de GLFW
        glfwFreeCallbacks(window)
        glfwDestroyWindow(window)

        // Finalizar GLFW y liberar el callback de errores
        glfwTerminate()
        glfwSetErrorCallback(null)?.free()
    }

    /**
     * Inicializa GLFW, crea la ventana, configura eventos de teclado,
     * centra la ventana en el monitor principal y activa el contexto OpenGL con v-sync.
     */
    private fun init() {
        // Configurar un callback de error para que cualquier fallo de GLFW se imprima en System.err.
        GLFWErrorCallback.createPrint(System.err).set()

        // Inicializar GLFW. La mayoría de funciones de GLFW fallarán si no se llama antes a glfwInit().
        if (!glfwInit()) {
            throw IllegalStateException("No se pudo inicializar GLFW")
        }

        // Configurar las opciones (hints) de la ventana antes de crearla
        glfwDefaultWindowHints() // Opcional: restablece las opciones actuales a sus valores por defecto
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE) // Mantener oculta la ventana hasta terminar de centrarla
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE) // Permitir que el usuario redimensione la ventana

        // Crear la ventana (ancho = 300, alto = 300, título = "Hello World!").
        // Los dos últimos parámetros (monitor y share) en NULL crean una ventana normal sin compartir contexto.
        window = glfwCreateWindow(300, 300, "Hello World!", NULL, NULL)
        if (window == NULL) {
            throw RuntimeException("No se pudo crear la ventana de GLFW")
        }

        // Registrar un callback de teclado: se invoca cada vez que se presiona, repite o suelta una tecla.
        // Usamos 'win' en lugar de 'window' para no sombrear la propiedad de la clase, y '_' en parámetros sin uso.
        glfwSetKeyCallback(window) { win, key, _, action, _ ->
            if (key == GLFW_KEY_ESCAPE && action == GLFW_RELEASE) {
                // Marca la ventana para cerrarse; el bucle en loop() detectará este estado y saldrá
                glfwSetWindowShouldClose(win, true)
            }
        }

        // Obtener el stack de memoria nativa del hilo actual y empujar un nuevo marco (frame).
        // Al salir del bloque .use { ... }, la memoria reservada en este stack se libera automáticamente.
        stackPush().use { stack ->
            // Reservamos espacio nativo para dos enteros (equivalente a int* en C) para recibir ancho y alto
            val pWidth: IntBuffer = stack.mallocInt(1)
            val pHeight: IntBuffer = stack.mallocInt(1)

            // Obtener el tamaño actual de la ventana (por referencia usando los IntBuffer)
            glfwGetWindowSize(window, pWidth, pHeight)

            // Obtener la resolución del monitor principal
            val vidmode: GLFWVidMode = glfwGetVideoMode(glfwGetPrimaryMonitor())
                ?: throw IllegalStateException("No se pudo obtener el modo de vídeo del monitor principal")

            // Centrar la ventana en el monitor principal
            glfwSetWindowPos(
                window,
                (vidmode.width() - pWidth.get(0)) / 2,
                (vidmode.height() - pHeight.get(0)) / 2
            )
        }

        // Asociar el contexto de OpenGL de esta ventana al hilo actual
        glfwMakeContextCurrent(window)
        // Activar v-sync (sincroniza el intercambio de buffers con la tasa de refresco del monitor)
        glfwSwapInterval(1)

        // Mostrar la ventana ya configurada y centrada
        glfwShowWindow(window)
    }

    /**
     * Bucle principal de renderizado: limpia la pantalla en cada fotograma,
     * intercambia los buffers y procesa los eventos de ventana/entrada.
     */
    private fun loop() {
        // Línea crítica para la interoperación entre LWJGL y el contexto OpenGL de GLFW.
        // Detecta el contexto activo en este hilo, crea GLCapabilities y habilita las funciones de OpenGL.
        GL.createCapabilities()

        // Establecer el color de limpieza (RGBA: rojo = 1.0, verde = 0.0, azul = 0.0, alfa = 0.0)
        glClearColor(1.0f, 0.0f, 0.0f, 0.0f)

        // Ejecutar el bucle hasta que el usuario cierre la ventana o presione ESCAPE
        while (!glfwWindowShouldClose(window)) {
            // Limpiar el framebuffer (buffer de color y buffer de profundidad) con el color configurado
            glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)

            // Intercambiar el buffer trasero (donde dibujamos) con el delantero (el que se muestra en pantalla)
            glfwSwapBuffers(window)

            // Procesar eventos pendientes (teclado, ratón, cierre de ventana).
            // El callback de teclado configurado en init() se ejecuta durante esta llamada.
            glfwPollEvents()
        }
    }
}

/**
 * Punto de entrada del programa en Kotlin (fuera de la clase HelloWorld).
 */
fun main() {
    HelloWorld().run()
}
