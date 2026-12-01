# Capítulo 01 - Primeros pasos

En este libro aprenderemos las principales técnicas implicadas en el desarrollo de juegos 3D usando [OpenGL](https://www.opengl.org). Desarrollaremos nuestros ejemplos en Java (adaptados a Kotlin en esta guía) y utilizaremos la biblioteca Lightweight Java Game Library [LWJGL](http://www.lwjgl.org/). La biblioteca LWJGL permite el acceso a APIs de bajo nivel (Application Programming Interface) como OpenGL desde la JVM.

LWJGL es una API de bajo nivel que actúa como un envoltorio (wrapper) alrededor de OpenGL. Por lo tanto, si tu idea es empezar a crear juegos 3D en un corto período de tiempo, quizás deberías considerar otras alternativas como [jMonkeyEngine](https://jmonkeyengine.org) o [Unity](https::/unity.com). Al utilizar esta API de bajo nivel tendrás que pasar por muchos conceptos y escribir muchas líneas de código antes de ver resultados. La ventaja de hacerlo de esta manera es que obtendrás una comprensión mucho mejor de los gráficos 3D y siempre tendrás el control.

Respecto a Java, necesitarás al menos Java 17. Así que el primer paso, en caso de que no tengas instalada esa versión, es descargar el SDK de Java. Puedes descargar los binarios de OpenJDK [aquí](https://jdk.java.net/17/). En cualquier caso, este libro asume que tienes una comprensión moderada del lenguaje Java/Kotlin. Si no es tu caso, deberías adquirir primero un conocimiento adecuado del lenguaje.

La mejor manera de trabajar con los ejemplos es clonar el repositorio de GitHub. Puedes descargar todo el repositorio como un zip y extraerlo en la carpeta que desees o clonarlo usando el siguiente comando: `git clone https://github.com/lwjglgamedev/lwjglbook.git`. En ambos casos tendrás una carpeta raíz que contiene una subcarpeta por capítulo.

Puedes usar el IDE que prefieras para ejecutar los ejemplos. Puedes descargar IntelliJ IDEA, que cuenta con un buen soporte tanto para Java como para Kotlin. IntelliJ ofrece una versión gratuita de código abierto, la versión Community, que puedes descargar desde aquí: [https://www.jetbrains.com/idea/download/](https://www.jetbrains.com/idea/download/).

![IntelliJ](assets/intellij.png)

Cuando abras el código fuente en tu IDE puedes abrir la carpeta raíz que contiene todos los capítulos (el proyecto padre) o cada capítulo de forma independiente. En el primer caso, recuerda configurar correctamente el directorio de trabajo (working directory) para cada capítulo apuntando a la carpeta raíz del capítulo. Los ejemplos intentarán acceder a los archivos usando rutas relativas asumiendo que la carpeta raíz es la carpeta base del capítulo.

Para compilar nuestros ejemplos utilizaremos [Maven](https://maven.apache.org/). Maven ya está integrado en la mayoría de los IDEs y puedes abrir directamente los distintos ejemplos dentro de ellos. Simplemente abre la carpeta que contiene el ejemplo del capítulo e IntelliJ detectará que es un proyecto Maven. ![Maven](assets/maven_project.png)

Maven construye proyectos basándose en un archivo XML llamado `pom.xml` (Project Object Model), que gestiona las dependencias del proyecto (las bibliotecas que necesitas usar) y los pasos que se deben realizar durante el proceso de compilación. Maven sigue el principio de convención sobre configuración; es decir, si te ciñes a la estructura estándar del proyecto y a las convenciones de nombres, el archivo de configuración no necesita indicar explícitamente dónde están los archivos fuente o dónde deben ubicarse las clases compiladas.

Este libro no pretende ser un tutorial de Maven, así que busca información al respecto en la web en caso de que la necesites. La carpeta raíz del código fuente define un proyecto padre que establece los plugins a utilizar y recopila las versiones de las bibliotecas empleadas. Por lo tanto, encontrarás allí un archivo `pom.xml` que define acciones y propiedades comunes para todos los capítulos, los cuales se gestionan como subproyectos.

LWJGL 3.1 introdujo algunos cambios en la forma en que se construye el proyecto. Ahora el código base es mucho más modular y podemos ser más selectivos con los paquetes que queremos utilizar en lugar de usar un archivo jar monolítico gigante. Esto tiene un coste: ahora debes especificar cuidadosamente las dependencias una por una. Sin embargo, la página de [descarga](https://www.lwjgl.org/download) incluye una práctica herramienta que genera el archivo pom por ti. En nuestro caso, usaremos primero los bindings de GLFW y OpenGL. Puedes comprobar cómo luce el archivo pom en el código fuente.

La dependencia de plataforma de LWJGL ya se encarga de desempaquetar las bibliotecas nativas para tu plataforma, por lo que no hay necesidad de usar otros plugins (como `mavennatives`). Solo necesitamos configurar tres perfiles para establecer una propiedad que configurará la plataforma de LWJGL. Los perfiles establecerán los valores correctos de esa propiedad para las familias Windows, Linux y Mac OS.

```xml
    <profiles>
        <profile>
            <id>windows-profile</id>
            <activation>
                <os>
                    <family>Windows</family>
                </os>
            </activation>
            <properties>
                <native.target>natives-windows</native.target>
            </properties>                
        </profile>
        <profile>
            <id>linux-profile</id>
            <activation>
                <os>
                    <family>Linux</family>
                </os>
            </activation>
            <properties>
                <native.target>natives-linux</native.target>
            </properties>                
        </profile>
        <profile>
            <id>OSX-profile</id>
            <activation>
                <os>
                    <family>mac</family>
                </os>
            </activation>
            <properties>
                <native.target>natives-osx</native.target>
            </properties>
        </profile>
    </profiles>
```

Dentro de cada proyecto, la dependencia de plataforma de LWJGL utilizará la propiedad correcta establecida en el perfil para la plataforma actual.

```xml
        <dependency>
            <groupId>org.lwjgl</groupId>
            <artifactId>lwjgl-platform</artifactId>
            <version>${lwjgl.version}</version>
            <classifier>${native.target}</classifier>
        </dependency>
```

Además de eso, cada proyecto genera un jar ejecutable (uno que se puede ejecutar escribiendo java -jar nombre\_del\_jar.jar). Esto se logra mediante el uso del `maven-jar-plugin`, que crea un jar con un archivo `MANIFEST.MF` con los valores correctos. El atributo más importante de ese archivo es `Main-Class`, que establece el punto de entrada del programa. Adicionalmente, todas las dependencias se configuran como entradas en el atributo `Class-Path` de dicho archivo. Para ejecutarlo en otro ordenador, solo necesitas copiar el archivo jar principal y el directorio lib (con todos los jars incluidos en él) que se encuentran dentro del directorio target.

Los jars que contienen las clases de LWJGL también contienen las bibliotecas nativas. LWJGL también se encargará de extraerlas y añadirlas a la ruta donde la JVM buscará las bibliotecas.

El código fuente de este capítulo está tomado directamente del ejemplo de primeros pasos en el sitio de LWJGL [http://www.lwjgl.org/guide](http://www.lwjgl.org/guide). Aunque está muy bien documentado, repasemos el código fuente y expliquemos las partes más relevantes. Dado que pegar el código fuente completo de cada clase lo haría imposible de leer, incluiremos fragmentos. Para que comprendas mejor a qué clase pertenece cada fragmento específico, siempre incluiremos la cabecera de la clase en cada fragmento. Usaremos tres puntos (`...`) para indicar que hay más código antes o después del fragmento. El ejemplo está contenido en una única clase llamada `HelloWorld` que comienza así:

```kotlin
package org.lwjglb

import org.lwjgl.Version
import org.lwjgl.glfw.*
import org.lwjgl.glfw.Callbacks.glfwFreeCallbacks
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11.*
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryStack.stackPush
import org.lwjgl.system.MemoryUtil.NULL
import java.nio.IntBuffer

class HelloWorld {

    // El identificador (handle) de la ventana
    private var window: Long = 0L

    ...
}

fun main() {
    HelloWorld().run()
}
```

La clase simplemente almacena una referencia al identificador (handle) de una ventana (veremos qué significa esto más adelante), y en la función `main` simplemente llamamos al método `run`. Empecemos a diseccionar ese método:

```kotlin
class HelloWorld {
    ...
    fun run() {
        println("Hello LWJGL ${Version.getVersion()}!")

        init()
        loop()

        // Libera los callbacks de la ventana y destruye la ventana
        glfwFreeCallbacks(window)
        glfwDestroyWindow(window)

        // Finaliza GLFW y libera el callback de error
        glfwTerminate()
        glfwSetErrorCallback(null)?.free()
    }
    ...
}
```

Este método simplemente llama al método `init` para inicializar la aplicación y luego llama al método `loop`, que es básicamente un bucle infinito que renderiza en una ventana. Cuando el método `loop` termina, simplemente necesitamos liberar algunos recursos creados durante la inicialización (la ventana de GLFW). Empecemos por el método `init`.

```kotlin
class HelloWorld {
    ...
    private fun init() {
        // Configura un callback de error. La implementación por defecto
        // imprimirá el mensaje de error en System.err.
        GLFWErrorCallback.createPrint(System.err).set()

        // Inicializa GLFW. La mayoría de funciones de GLFW no funcionarán antes de hacer esto.
        if (!glfwInit()) {
            throw IllegalStateException("Unable to initialize GLFW")
        }

        // Configura GLFW
        glfwDefaultWindowHints() // opcional, los hints de ventana actuales ya son los predeterminados
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE) // la ventana permanecerá oculta tras su creación
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE) // la ventana será redimensionable

        // Crea la ventana
        window = glfwCreateWindow(300, 300, "Hello World!", NULL, NULL)
        if (window == NULL) {
            throw RuntimeException("Failed to create the GLFW window")
        }

        // Configura un callback de teclado. Se llamará cada vez que una tecla se presione, repita o suelte.
        glfwSetKeyCallback(window) { window, key, scancode, action, mods ->
            if (key == GLFW_KEY_ESCAPE && action == GLFW_RELEASE) {
                glfwSetWindowShouldClose(window, true) // Lo detectaremos en el bucle de renderizado
            }
        }
        ...
    }
    ...
}
```

Comenzamos invocando a [GLFW](https://www.glfw.org/), que es una biblioteca para gestionar componentes de interfaz gráfica (ventanas, etc.) y eventos (pulsaciones de teclas, movimientos del ratón, etc.) con un contexto OpenGL adjunto de manera directa. Actualmente, no puedes usar Swing o AWT directamente para renderizar OpenGL. Si quieres usar AWT puedes echar un vistazo a [lwjgl3-awt](https://github.com/LWJGLX/lwjgl3-awt), pero en este libro nos quedaremos con GLFW. Primero inicializamos la biblioteca GLFW y configuramos algunos parámetros para la inicialización de la ventana (como si es redimensionable o no). La ventana se crea llamando a `glfwCreateWindow`, que recibe el ancho, el alto y el título de la ventana. Esta función devuelve un identificador (handle), que necesitamos almacenar para poder usarlo con cualquier otra función relacionada con GLFW. Después de eso, establecemos un callback de teclado, es decir, una función que se llamará cuando se presione una tecla. En este caso solo queremos detectar si se pulsa la tecla `ESC` para cerrar la ventana. Continuemos con el método `init`:

```kotlin
class HelloWorld {
    ...
    private fun init() {
        ...
        // Obtiene la pila del hilo y añade un nuevo marco (frame)
        stackPush().use { stack ->
            val pWidth: IntBuffer = stack.mallocInt(1) // int*
            val pHeight: IntBuffer = stack.mallocInt(1) // int*

            // Obtiene el tamaño de la ventana pasado a glfwCreateWindow
            glfwGetWindowSize(window, pWidth, pHeight)

            // Obtiene la resolución del monitor principal
            val vidmode = glfwGetVideoMode(glfwGetPrimaryMonitor())!!

            // Centra la ventana
            glfwSetWindowPos(
                window,
                (vidmode.width() - pWidth.get(0)) / 2,
                (vidmode.height() - pHeight.get(0)) / 2
            )
        } // el marco de la pila se libera automáticamente

        // Hace que el contexto de OpenGL sea el actual
        glfwMakeContextCurrent(window)
        // Habilita v-sync
        glfwSwapInterval(1)

        // Hace visible la ventana
        glfwShowWindow(window)
    }
    ...
}
```

Aunque lo explicaremos en los próximos capítulos, verás aquí una clase clave en LWJGL que es `MemoryStack`. Como se ha dicho antes, LWJGL proporciona envoltorios alrededor de bibliotecas nativas (funciones basadas en C). Java y Kotlin no tienen el concepto de punteros (al menos pensando en términos de C), por lo que pasar estructuras a funciones de C no es una tarea directa. Para compartir esas estructuras y tener parámetros pasados por referencia, como en el ejemplo anterior, necesitamos reservar memoria a la que pueda acceder el código nativo. LWJGL proporciona la clase `MemoryStack`, que nos permite reservar memoria o estructuras accesibles de forma nativa que se limpian automáticamente (de hecho, se devuelven a una estructura tipo pool para poder reutilizarse) cuando salimos del ámbito donde se llama al método `stackPush`. Toda memoria o estructura accesible de forma nativa se instancia a través de esta clase de pila. En el ejemplo anterior necesitamos llamar a `glfwGetWindowSize` para obtener las dimensiones de la ventana. Los valores se devuelven utilizando un enfoque de paso por referencia, por lo que necesitamos reservar dos enteros (en forma de dos `IntBuffer`). Con esa información y las dimensiones del monitor podemos centrar la ventana, configurar OpenGL, habilitar v-sync (más sobre esto en el próximo capítulo) y, finalmente, mostrar la ventana.

Ahora necesitamos un bucle infinito para renderizar algo de manera continua:

```kotlin
class HelloWorld {
    ...
    private fun loop() {
        // Esta línea es crítica para la interoperación de LWJGL con el contexto
        // OpenGL de GLFW, o cualquier contexto gestionado externamente.
        // LWJGL detecta el contexto actual en el hilo actual,
        // crea la instancia de GLCapabilities y deja disponibles
        // los bindings de OpenGL para su uso.
        GL.createCapabilities()

        // Establece el color de limpieza
        glClearColor(1.0f, 0.0f, 0.0f, 0.0f)

        // Ejecuta el bucle de renderizado hasta que el usuario intente cerrar
        // la ventana o haya presionado la tecla ESCAPE.
        while (!glfwWindowShouldClose(window)) {
            glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT) // limpia el framebuffer

            glfwSwapBuffers(window) // intercambia los buffers de color

            // Consulta los eventos de la ventana. El callback de teclado anterior solo
            // se invocará durante esta llamada.
            glfwPollEvents()
        }
    }
    ...
}
```

Primero creamos el contexto de OpenGL, configuramos el color de limpieza y realizamos una operación de limpieza (sobre los buffers de color y profundidad) en cada iteración, consultando los eventos de teclado para detectar si la ventana debe cerrarse. Explicaremos estos conceptos en detalle a lo largo de los próximos capítulos. Sin embargo, para completar la explicación, el renderizado se realiza sobre un objetivo, en este caso sobre un buffer que contiene información de color y valores de profundidad (para 3D); después de haber terminado de renderizar sobre estos buffers, simplemente tenemos que informar a GLFW de que este buffer está listo para mostrarse llamando a `glfwSwapBuffers`. GLFW mantendrá varios buffers para que podamos realizar operaciones de renderizado sobre un buffer mientras el otro se presenta en la ventana (si no, tendríamos artefactos de parpadeo).

Si tienes tu entorno configurado correctamente deberías poder ejecutarlo y ver una ventana con un fondo rojo.

![Hola Mundo](assets/hello_world.png)

El código fuente de este capítulo se encuentra [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-01).

[Siguiente capítulo](../chapter-02/chapter-02.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-01) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-01)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
