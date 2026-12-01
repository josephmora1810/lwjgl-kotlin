# Capítulo 03 - Nuestro primer triángulo

En este capítulo renderizaremos nuestro primer triángulo en pantalla e introduciremos las bases de un pipeline gráfico programable. Pero, antes de eso, explicaremos primero los fundamentos de los sistemas de coordenadas, intentando presentar algunos conceptos matemáticos fundamentales de forma sencilla para respaldar las técnicas y temas que abordaremos en capítulos posteriores. Asumiremos algunas simplificaciones que pueden sacrificar algo de precisión en aras de la legibilidad.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-03).

## Breve introducción a las coordenadas

Ubicamos los objetos en el espacio especificando sus coordenadas. Piensa en un mapa: especificas un punto en un mapa indicando su latitud o su longitud. Con solo un par de números, un punto queda identificado con precisión. Ese par de números son las coordenadas del punto (en realidad las cosas son un poco más complejas, ya que un mapa es la proyección de un elipsoide no perfecto, la Tierra, por lo que se necesitan más datos, pero es una buena analogía).

Un sistema de coordenadas es un sistema que emplea uno o más números, es decir, una o más componentes, para especificar de forma única la posición de un punto. Existen diferentes sistemas de coordenadas (cartesiano, polar, etc.) y se pueden transformar coordenadas de un sistema a otro. Nosotros utilizaremos el sistema de coordenadas cartesianas.

En el sistema de coordenadas cartesianas, para dos dimensiones, una coordenada se define mediante dos números que miden la distancia con signo a dos ejes perpendiculares, x e y.

![Sistema de coordenadas cartesianas](assets/cartesian_coordinate_system.png)

Siguiendo con la analogía del mapa, los sistemas de coordenadas definen un origen. Para las coordenadas geográficas, el origen se establece en el punto donde se cruzan el ecuador y el meridiano cero. Dependiendo de dónde establezcamos el origen, las coordenadas de un punto específico serán diferentes. Un sistema de coordenadas también puede definir la orientación de los ejes. En la figura anterior, la coordenada x aumenta a medida que nos movemos hacia la derecha y la coordenada y aumenta a medida que nos movemos hacia arriba. Pero también podríamos definir un sistema de coordenadas cartesianas alternativo con una orientación de ejes diferente, en el cual obtendríamos coordenadas distintas.

![Sistema de coordenadas cartesianas alternativo](assets/alt_cartesian_coordinate_system.png)

Como puedes ver, necesitamos definir algunos parámetros arbitrarios, como el origen y la orientación de los ejes, para dar el significado adecuado al par de números que constituyen una coordenada. Nos referiremos a ese sistema de coordenadas junto con el conjunto de parámetros arbitrarios como el espacio de coordenadas. Para trabajar con un conjunto de coordenadas debemos utilizar el mismo espacio de coordenadas. La buena noticia es que podemos transformar coordenadas de un espacio a otro simplemente realizando traslaciones y rotaciones.

Si trabajamos con coordenadas 3D necesitamos un eje adicional, el eje z. Las coordenadas 3D estarán formadas por un conjunto de tres números (x, y, z).

![Sistema de coordenadas cartesianas 3D](assets/3d_cartesian_coordinate_system.png)

Al igual que en los espacios de coordenadas cartesianas 2D, podemos cambiar la orientación de los ejes en los espacios de coordenadas 3D siempre que los ejes sean perpendiculares. La siguiente figura muestra otro espacio de coordenadas 3D.

![Sistema de coordenadas cartesianas 3D alternativo](assets/alt_3d_cartesian_coordinate_system.png)

Las coordenadas 3D pueden clasificarse en dos tipos: de mano izquierda (left-handed) y de mano derecha (right-handed). ¿Cómo sabes de qué tipo es? Toma tu mano y forma una "L" entre tu dedo pulgar y tu dedo índice; el dedo corazón debe apuntar en una dirección perpendicular a los otros dos. El pulgar debe apuntar en la dirección en la que aumenta el eje x, el índice debe apuntar hacia donde aumenta el eje y, y el dedo corazón debe apuntar hacia donde aumenta el eje z. Si puedes hacerlo con tu mano izquierda, entonces es de mano izquierda; si necesitas usar tu mano derecha, es de mano derecha.

![Mano derecha frente a mano izquierda](assets/righthanded_lefthanded.png)

Todos los espacios de coordenadas 2D son equivalentes, ya que aplicando una rotación podemos transformar de uno a otro. Los espacios de coordenadas 3D, por el contrario, no son todos iguales. Solo puedes transformar de uno a otro aplicando una rotación si ambos tienen la misma quiralidad (handedness), es decir, si ambos son de mano izquierda o ambos son de mano derecha.

Ahora que hemos definido algunos conceptos básicos, hablemos de algunos términos de uso común al trabajar con gráficos 3D. Cuando expliquemos en capítulos posteriores cómo renderizar modelos 3D veremos que utilizamos diferentes espacios de coordenadas 3D; esto se debe a que cada uno de esos espacios de coordenadas tiene un contexto, un propósito. Un conjunto de coordenadas carece de significado a menos que se refiera a algo. Cuando examinas estas coordenadas (40.438031, -3.676626) pueden decirte algo o no. Pero si digo que son coordenadas geográficas (latitud y longitud) verás que corresponden a un lugar en Madrid.

Cuando carguemos objetos 3D obtendremos un conjunto de coordenadas 3D. Esas coordenadas están expresadas en un espacio de coordenadas 3D llamado espacio de coordenadas del objeto (object coordinate space). Cuando los diseñadores gráficos crean esos modelos 3D no saben nada acerca de la escena 3D en la que se mostrará el modelo, por lo que solo pueden definir las coordenadas utilizando un espacio de coordenadas que únicamente es relevante para el propio modelo.

Cuando dibujemos una escena 3D, todos nuestros objetos 3D serán relativos al llamado espacio de coordenadas del mundo (world space). Necesitaremos transformar desde el espacio del objeto 3D a las coordenadas del espacio del mundo. Algunos objetos tendrán que rotarse, estirarse o ampliarse y trasladarse para mostrarse correctamente en una escena 3D.

También necesitaremos restringir el rango del espacio 3D que se muestra, lo cual es como mover una cámara a través de nuestro espacio 3D. Entonces necesitaremos transformar las coordenadas del espacio del mundo a coordenadas del espacio de cámara o de vista (camera o view space). Finalmente, estas coordenadas deben transformarse en coordenadas de pantalla, que son 2D, por lo que necesitamos proyectar las coordenadas 3D de vista a un espacio de coordenadas de pantalla 2D.

La siguiente imagen muestra las coordenadas de OpenGL (el eje z es perpendicular a la pantalla) y las coordenadas están comprendidas entre -1 y +1.

![Coordenadas de OpenGL](assets/opengl_coordinates.png)

## Tu primer triángulo

Ahora podemos empezar a aprender los procesos que tienen lugar al renderizar una escena usando OpenGL. Si estás acostumbrado a versiones anteriores de OpenGL, es decir, al pipeline de función fija (*fixed-function pipeline*), es posible que termines este capítulo preguntándote por qué necesita ser tan complejo. Puede que acabes pensando que dibujar una figura simple en la pantalla no debería requerir tantos conceptos ni tantas líneas de código. Déjame darte un consejo si piensas de esa manera: en realidad es más simple y mucho más flexible. Solo tienes que darle una oportunidad. El OpenGL moderno te permite pensar en un problema a la vez y te deja organizar tu código y tus procesos de una forma más lógica.

La secuencia de pasos que termina dibujando una representación 3D en tu pantalla 2D se llama pipeline gráfico (*graphics pipeline*). Las primeras versiones de OpenGL empleaban un modelo denominado pipeline de función fija. Este modelo utilizaba una serie de pasos en el proceso de renderizado que definían un conjunto fijo de operaciones. El programador estaba limitado al conjunto de funciones disponibles para cada paso y solo podía establecer algunos parámetros para ajustarlo. Por lo tanto, los efectos y las operaciones que podían aplicarse estaban limitados por la propia API (por ejemplo, «establecer niebla» o «añadir luz», pero la implementación de esas funciones era fija y no podía modificarse).

El pipeline gráfico estaba compuesto por estos pasos:

![Pipeline gráfico](assets/rendering_pipeline.png)

OpenGL 2.0 introdujo el concepto de pipeline programable. En este modelo, los distintos pasos que componen el pipeline gráfico pueden controlarse o programarse mediante un conjunto de programas específicos llamados *shaders*. La siguiente imagen muestra una versión simplificada del pipeline programable de OpenGL:

![Pipeline programable](assets/rendering_pipeline_2.png)

El renderizado comienza tomando como entrada una lista de vértices en forma de *Vertex Buffers*. Pero, ¿qué es un vértice? Un vértice es cualquier estructura de datos que pueda usarse como entrada para renderizar una escena. Por ahora puedes pensar en él como una estructura que describe un punto en el espacio 2D o 3D. ¿Y cómo describes un punto en un espacio 3D? Especificando sus coordenadas x, y y z. ¿Y qué es un *Vertex Buffer*? Un *Vertex Buffer* es otra estructura de datos que empaqueta todos los vértices que necesitan renderizarse, usando arreglos de vértices (*vertex arrays*), y pone esa información a disposición de los *shaders* en el pipeline gráfico.

Esos vértices son procesados por el *vertex shader*, cuyo propósito principal es calcular la posición proyectada de cada vértice en el espacio de la pantalla. Este *shader* también puede generar otras salidas relacionadas con el color o la textura, pero su objetivo principal es proyectar los vértices en el espacio de la pantalla, es decir, generar puntos.

La etapa de procesamiento de geometría (*geometry processing*) conecta los vértices transformados por el *vertex shader* para formar triángulos. Lo hace teniendo en cuenta el orden en que se almacenaron los vértices y agrupándolos según distintos modelos. ¿Por qué triángulos? Un triángulo es como la unidad básica de trabajo para las tarjetas gráficas. Es una figura geométrica sencilla que puede combinarse y transformarse para construir escenas 3D complejas. Esta etapa también puede utilizar un *shader* específico para agrupar los vértices.

La etapa de rasterización (*rasterization*) toma los triángulos generados en las etapas anteriores, los recorta (*clips*) y los transforma en fragmentos del tamaño de un píxel. Esos fragmentos son utilizados durante la etapa de procesamiento de fragmentos (*fragment processing*) por el *fragment shader* para generar píxeles, asignándoles el color final que se escribe en el *framebuffer*. El *framebuffer* es el resultado final del pipeline gráfico. Contiene el valor de cada píxel que debe dibujarse en la pantalla.

Ten en cuenta que las tarjetas 3D están diseñadas para paralelizar todas las operaciones descritas anteriormente. Los datos de entrada se procesan en paralelo para generar la escena final.

Así que empecemos a escribir nuestro primer programa *shader*. Los *shaders* se escriben usando el lenguaje GLSL (*OpenGL Shading Language*), que está basado en ANSI C. Primero crearemos un archivo llamado «`scene.vert`» (la extensión corresponde a *Vertex Shader*) dentro del directorio `resources\shaders` con el siguiente contenido:

```glsl
#version 330

layout (location=0) in vec3 inPosition;

void main()
{
    gl_Position = vec4(inPosition, 1.0);
}
```

La primera línea es una directiva que indica la versión del lenguaje GLSL que estamos usando. La siguiente tabla relaciona la versión de GLSL, la versión de OpenGL que coincide con dicha versión y la directiva que debe usarse (Wikipedia: [https://en.wikipedia.org/wiki/OpenGL\_Shading\_Language#Versions](https://en.wikipedia.org/wiki/OpenGL_Shading_Language#Versions)).

| Versión GLS | Versión OpenGL | Preprocesador del Shader |
| ----------- | -------------- | ------------------------ |
| 1.10.59     | 2.0            | #version 110             |
| 1.20.8      | 2.1            | #version 120             |
| 1.30.10     | 3.0            | #version 130             |
| 1.40.08     | 3.1            | #version 140             |
| 1.50.11     | 3.2            | #version 150             |
| 3.30.6      | 3.3            | #version 330             |
| 4.00.9      | 4.0            | #version 400             |
| 4.10.6      | 4.1            | #version 410             |
| 4.20.11     | 4.2            | #version 420             |
| 4.30.8      | 4.3            | #version 430             |
| 4.40        | 4.4            | #version 440             |
| 4.50        | 4.5            | #version 450             |

La segunda línea especifica el formato de entrada para este *shader*. Los datos en un búfer de OpenGL pueden ser lo que queramos; es decir, el lenguaje no te obliga a pasar una estructura de datos específica con una semántica predefinida. Desde el punto de vista del *shader*, simplemente espera recibir un búfer con datos. Puede ser una posición, una posición con información adicional o cualquier otra cosa que deseemos. En este ejemplo, desde la perspectiva del *vertex shader*, solo está recibiendo un arreglo de flotantes. Cuando rellenamos el búfer, definimos los bloques del búfer que van a ser procesados por el *shader*.

Por lo tanto, primero necesitamos convertir ese bloque en algo que tenga sentido para nosotros. En este caso estamos diciendo que, empezando desde la posición 0, esperamos recibir un vector compuesto por 3 atributos (x, y, z).

El *shader* tiene un bloque `main` como cualquier otro programa en C, que en este caso es muy sencillo. Simplemente devuelve la posición recibida en la variable de salida `gl_Position` sin aplicar ninguna transformación. Quizás te estés preguntando por qué el vector de tres atributos se ha convertido en un vector de cuatro atributos (`vec4`). Esto se debe a que `gl_Position` espera el resultado en formato `vec4`, ya que utiliza coordenadas homogéneas. Es decir, espera algo con la forma (x, y, z, w), donde w representa una dimensión adicional. ¿Por qué añadir otra dimensión? En capítulos posteriores verás que la mayoría de las operaciones que necesitamos realizar se basan en vectores y matrices. Algunas de esas operaciones no pueden combinarse si no tenemos esa dimensión adicional. Por ejemplo, no podríamos combinar operaciones de rotación y traslación. (Si quieres profundizar en esto, esta dimensión adicional nos permite combinar transformaciones afines y lineales. Puedes aprender más sobre ello leyendo el excelente libro «3D Math Primer for Graphics and Game Development», de Fletcher Dunn e Ian Parberry).

Echemos ahora un vistazo a nuestro primer *fragment shader*. Crearemos un archivo llamado «`scene.frag`» (la extensión corresponde a *Fragment Shader*) dentro del directorio `resources` con el siguiente contenido:

```glsl
#version 330

out vec4 fragColor;

void main()
{
    fragColor = vec4(1.0, 0.0, 0.0, 1.0);
}
```

La estructura es bastante similar a la de nuestro *vertex shader*. En este caso estableceremos un color fijo para cada fragmento. La variable de salida se define en la segunda línea como un `vec4 fragColor`.

Ahora que tenemos nuestros *shaders* creados, ¿cómo los usamos? Necesitaremos crear una nueva clase llamada `ShaderProgram`, que básicamente recibe el código fuente de los diferentes módulos de *shader* (vértice, fragmento), los compila y los enlaza entre sí para generar un programa *shader*. Esta es la secuencia de pasos que debemos seguir:

1. Crear un programa de OpenGL.
2. Cargar los módulos del programa *shader* (*vertex* o *fragment shaders*).
3. Para cada *shader*, crear un nuevo módulo de *shader* y especificar su tipo (vértice, fragmento).
4. Compilar el *shader*.
5. Adjuntar el *shader* al programa.
6. Enlazar el programa.

Al final, el programa *shader* quedará cargado en la GPU y podremos utilizarlo haciendo referencia a un identificador, el identificador del programa.

```kotlin
package org.lwjglb.engine.graph

import org.lwjgl.opengl.GL30.*
import org.lwjglb.engine.Utils

open class ShaderProgram(shaderModuleDataList: List<ShaderModuleData>) {

    val programId: Int = glCreateProgram()

    init {
        if (programId == 0) {
            throw RuntimeException("No se pudo crear el Shader")
        }

        val shaderModules = shaderModuleDataList.map { s ->
            createShader(Utils.readFile(s.shaderFile), s.shaderType)
        }

        link(shaderModules)
    }

    fun bind() {
        glUseProgram(programId)
    }

    fun cleanup() {
        unbind()
        if (programId != 0) {
            glDeleteProgram(programId)
        }
    }

    protected fun createShader(shaderCode: String, shaderType: Int): Int {
        val shaderId = glCreateShader(shaderType)
        if (shaderId == 0) {
            throw RuntimeException("Error al crear el shader. Tipo: $shaderType")
        }

        glShaderSource(shaderId, shaderCode)
        glCompileShader(shaderId)

        if (glGetShaderi(shaderId, GL_COMPILE_STATUS) == 0) {
            throw RuntimeException("Error al compilar el código del Shader: ${glGetShaderInfoLog(shaderId, 1024)}")
        }

        glAttachShader(programId, shaderId)

        return shaderId
    }

    private fun link(shaderModules: List<Int>) {
        glLinkProgram(programId)
        if (glGetProgrami(programId, GL_LINK_STATUS) == 0) {
            throw RuntimeException("Error al enlazar el código del Shader: ${glGetProgramInfoLog(programId, 1024)}")
        }

        shaderModules.forEach { glDetachShader(programId, it) }
        shaderModules.forEach { glDeleteShader(it) }
    }

    fun unbind() {
        glUseProgram(0)
    }

    fun validate() {
        glValidateProgram(programId)
        if (glGetProgrami(programId, GL_VALIDATE_STATUS) == 0) {
            throw RuntimeException("Error al validar el código del Shader: ${glGetProgramInfoLog(programId, 1024)}")
        }
    }

    data class ShaderModuleData(val shaderFile: String, val shaderType: Int)
}
```

El constructor de `ShaderProgram` recibe una lista de instancias de `ShaderModuleData` que definen el tipo de módulo de *shader* (vértice, fragmento, etc.) y la ruta al archivo fuente que contiene el código del módulo. El constructor comienza creando un nuevo programa *shader* de OpenGL, compilando primero cada módulo de *shader* (invocando el método `createShader`) y finalmente enlazándolos todos juntos (invocando el método `link`). Una vez enlazado el programa *shader*, los *shaders* de vértices y fragmentos compilados pueden liberarse (llamando a `glDetachShader`).

El método `validate` básicamente llama a la función `glValidateProgram`. Esta función se utiliza principalmente con fines de depuración y no debería usarse cuando tu juego llegue a la fase de producción. Este método intenta validar si el *shader* es correcto dado el **estado actual de OpenGL**. Esto significa que la validación puede fallar en algunos casos incluso si el *shader* es correcto, debido a que el estado actual no está lo suficientemente completo para ejecutar el *shader* (puede que algunos datos aún no se hayan subido). Deberías llamarlo cuando todos los datos de entrada y salida necesarios estén correctamente enlazados (preferiblemente justo antes de realizar cualquier llamada de dibujo).

`ShaderProgram` también proporciona métodos para usar este programa en el renderizado, es decir, para vincularlo (`bind`), otro para desvincularlo (`unbind`) cuando terminamos con él y, finalmente, un método `cleanup` para liberar todos los recursos cuando ya no sean necesarios.

Crearemos una clase utilitaria llamada `Utils`, que en este caso define un método público para cargar un archivo en un `String`:

```kotlin
package org.lwjglb.engine

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Paths

object Utils {
    // Objeto de utilidad

    fun readFile(filePath: String): String {
        return try {
            String(Files.readAllBytes(Paths.get(filePath)))
        } catch (excp: IOException) {
            throw RuntimeException("Error al leer el archivo [$filePath]", excp)
        }
    }
}
```

También necesitaremos una nueva clase, llamada `Scene`, que almacenará los valores de nuestra escena 3D, como modelos, luces, etc. Por ahora solo almacena las mallas (*meshes*, conjuntos de vértices) de los modelos que queremos dibujar. Este es el código fuente de esa clase:

```kotlin
package org.lwjglb.engine.scene

import org.lwjglb.engine.graph.Mesh

class Scene {

    val meshMap: MutableMap<String, Mesh> = HashMap()

    fun addMesh(meshId: String, mesh: Mesh) {
        meshMap[meshId] = mesh
    }

    fun cleanup() {
        meshMap.values.forEach(Mesh::cleanup)
    }
}
```

Como puedes ver, simplemente almacena instancias de `Mesh` en un mapa, que posteriormente se utiliza para dibujar. Pero, ¿qué es un `Mesh`? Es básicamente nuestra forma de cargar los datos de los vértices en la GPU para que puedan usarse en el renderizado. Antes de describir en detalle la clase `Mesh`, veamos cómo puede usarse en nuestra clase `Main`:

```kotlin
class Main : IAppLogic {

    ...
    override fun init(window: Window, scene: Scene, render: Render) {
        val positions = floatArrayOf(
            0.0f, 0.5f, 0.0f,
            -0.5f, -0.5f, 0.0f,
            0.5f, -0.5f, 0.0f
        )
        val mesh = Mesh(positions, 3)
        scene.addMesh("triangle", mesh)
    }
    ...
}

fun main() {
    val main = Main()
    val gameEng = Engine("chapter-03", Window.WindowOptions(), main)
    gameEng.start()
}
```

En el método `init`, definimos un arreglo de flotantes (`FloatArray`) que contiene las coordenadas de los vértices de un triángulo. Como puedes ver, no hay estructura en ese arreglo; simplemente volcamos allí todas las coordenadas. Tal como está ahora, OpenGL no puede conocer la estructura de esos datos. Es solo una secuencia de flotantes. La siguiente imagen muestra el triángulo en nuestro sistema de coordenadas.

![Triángulo](assets/triangle_coordinates.png)

La clase que define la estructura de esos datos y los carga en la GPU es la clase `Mesh`, que se define así:

```kotlin
package org.lwjglb.engine.graph

import org.lwjgl.opengl.GL30.*
import org.lwjgl.system.MemoryUtil
import java.nio.FloatBuffer

class Mesh(positions: FloatArray, val numVertices: Int) {

    val vaoId: Int = glGenVertexArrays()
    private val vboIdList = mutableListOf<Int>()

    init {
        glBindVertexArray(vaoId)

        // VBO de posiciones
        val vboId = glGenBuffers()
        vboIdList.add(vboId)
        val positionsBuffer: FloatBuffer = MemoryUtil.memCallocFloat(positions.size)
        positionsBuffer.put(0, positions)
        glBindBuffer(GL_ARRAY_BUFFER, vboId)
        glBufferData(GL_ARRAY_BUFFER, positionsBuffer, GL_STATIC_DRAW)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 0, 0)

        glBindBuffer(GL_ARRAY_BUFFER, 0)
        glBindVertexArray(0)

        MemoryUtil.memFree(positionsBuffer)
    }

    fun cleanup() {
        vboIdList.forEach { glDeleteBuffers(it) }
        glDeleteVertexArrays(vaoId)
    }
}
```

Ahora estamos introduciendo dos conceptos importantes: los *Vertex Array Objects* (VAO) y los *Vertex Buffer Objects* (VBO). Si te pierdes en el código anterior, recuerda que al final lo que estamos haciendo es enviar a la memoria de la tarjeta gráfica los datos que modelan los objetos que queremos dibujar. Al almacenarlos, obtenemos un identificador que nos sirve más adelante para hacer referencia a ellos al dibujar.

Empecemos primero con los *Vertex Buffer Objects* (VBO). Un VBO es simplemente un búfer de memoria almacenado en la memoria de la tarjeta gráfica que guarda vértices. Aquí es donde transferiremos nuestro arreglo de flotantes que modela un triángulo. Como dijimos antes, OpenGL no sabe nada sobre nuestra estructura de datos. De hecho, puede contener no solo coordenadas, sino otra información como texturas, color, etc. Un *Vertex Array Object* (VAO) es un objeto que contiene uno o más VBO que suelen llamarse listas de atributos (*attribute lists*). Cada lista de atributos puede almacenar un tipo de dato: posición, color, textura, etc. Eres libre de almacenar lo que quieras en cada ranura.

Un VAO es como un envoltorio que agrupa un conjunto de definiciones para los datos que se van a almacenar en la tarjeta gráfica. Cuando creamos un VAO obtenemos un identificador. Usamos ese identificador para renderizarlo junto con los elementos que contiene utilizando las definiciones que especificamos durante su creación.

Repasemos entonces el código anterior. Lo primero que hacemos es crear el VAO (llamando a la función `glGenVertexArrays`) y vincularlo (llamando a la función `glBindVertexArray`). Después de eso, debemos crear el VBO (llamando a `glGenBuffers`) y colocar los datos en él. Para ello, almacenamos nuestro arreglo de flotantes en un `FloatBuffer`. Esto se debe principalmente a que debemos interactuar con la biblioteca OpenGL, que está escrita en C, por lo que debemos transformar nuestro arreglo de flotantes en algo que pueda ser gestionado por la biblioteca.

Usamos la clase `MemoryUtil` para crear el búfer en memoria fuera del *heap* (*off-heap*) de modo que sea accesible por la biblioteca OpenGL. Almacenamos los datos (con el método `put`). Recuerda que los objetos de Java y Kotlin se asignan en un espacio llamado *heap*. El *heap* es un gran bloque de memoria reservado en la memoria del proceso de la JVM. La memoria almacenada en el *heap* no puede ser accedida por código nativo (JNI, el mecanismo que permite llamar a código nativo desde la JVM, no lo permite). La única forma de compartir datos en memoria entre la JVM y el código nativo es asignando memoria directamente fuera del *heap*.

Si vienes de versiones anteriores de LWJGL, es importante destacar algunos puntos. Habrás notado que no usamos la clase de utilidad `BufferUtils` para crear los búferes. En su lugar usamos la clase `MemoryUtil`. Esto se debe a que `BufferUtils` no era muy eficiente y se ha mantenido únicamente por retrocompatibilidad. En cambio, LWJGL 3 propone dos métodos para la gestión de búferes:

* Búferes autogestionados, es decir, búferes que son recolectados automáticamente por el recolector de basura (*Garbage Collector*). Estos búferes se utilizan principalmente para operaciones de corta duración o para datos que se transfieren a la GPU y no necesitan permanecer en la memoria del proceso. Esto se logra utilizando la clase `org.lwjgl.system.MemoryStack`.
* Búferes gestionados manualmente. En este caso debemos liberarlos cuidadosamente una vez que hayamos terminado. Estos búferes están pensados para operaciones de larga duración o para grandes cantidades de datos. Esto se logra utilizando la clase `MemoryUtil`.

Puedes consultar los detalles aquí: [https://blog.lwjgl.org/memory-management-in-lwjgl-3/](https://blog.lwjgl.org/memory-management-in-lwjgl-3/).

En este caso específico, los datos de posiciones tienen una vida corta; una vez cargados los datos, ya no necesitamos ese búfer. Podrías pensar: ¿entonces por qué no usamos la clase `org.lwjgl.system.MemoryStack`? La razón para usar el segundo enfoque (la clase `MemoryUtil`) es que la pila de LWJGL es limitada. Si terminas cargando modelos grandes, podrías consumir todo el espacio disponible y obtener una excepción «Out of stack space». La desventaja de este enfoque es que debemos liberar manualmente la memoria una vez que hayamos terminado con ella llamando a `MemoryUtil.memFree`.

Después de eso, vinculamos el VBO (llamando a `glBindBuffer`) y cargamos los datos en él (llamando a la función `glBufferData`). Ahora viene la parte más importante. Debemos definir la estructura de nuestros datos y almacenarla en una de las listas de atributos del VAO. Esto se hace con la siguiente línea.

```kotlin
glVertexAttribPointer(0, 3, GL_FLOAT, false, 0, 0)
```

Los parámetros son:

* `index`: Especifica la ubicación donde el *shader* espera estos datos.
* `size`: Especifica el número de componentes por atributo de vértice (de 1 a 4). En este caso, estamos pasando coordenadas 3D, por lo que debe ser 3.
* `type`: Especifica el tipo de cada componente en el arreglo, en este caso un flotante (`GL_FLOAT`).
* `normalized`: Especifica si los valores deben normalizarse o no.
* `stride`: Especifica el desplazamiento en bytes entre atributos genéricos de vértice consecutivos. (Lo explicaremos más adelante).
* `offset`: Especifica un desplazamiento hasta el primer componente en el búfer.

Una vez que hemos terminado con nuestro VBO y nuestro VAO, podemos desvincularlos (vincularlos a 0).

Dado que estamos usando búferes autogestionados, una vez que finaliza el bloque `try` / `catch`, el búfer se limpia automáticamente.

La clase `Mesh` se completa con el método `cleanup`, que básicamente libera el VAO y el VBO, y algunas propiedades de solo lectura para obtener el número de vértices de la malla y el identificador del VAO. Al renderizar estos elementos, usaremos el identificador del VAO en las operaciones de dibujo.

Ahora pongamos todo esto a funcionar. Crearemos una nueva clase llamada `SceneRender` que realizará el renderizado de todos los modelos de nuestra escena y se define así:

```kotlin
package org.lwjglb.engine.graph

import org.lwjgl.opengl.GL30.*
import org.lwjglb.engine.scene.Scene

class SceneRender {

    private val shaderProgram: ShaderProgram

    init {
        val shaderModuleDataList = listOf(
            ShaderProgram.ShaderModuleData("resources/shaders/scene.vert", GL_VERTEX_SHADER),
            ShaderProgram.ShaderModuleData("resources/shaders/scene.frag", GL_FRAGMENT_SHADER)
        )
        shaderProgram = ShaderProgram(shaderModuleDataList)
    }

    fun cleanup() {
        shaderProgram.cleanup()
    }

    fun render(scene: Scene) {
        shaderProgram.bind()

        scene.meshMap.values.forEach { mesh ->
            glBindVertexArray(mesh.vaoId)
            glDrawArrays(GL_TRIANGLES, 0, mesh.numVertices)
        }

        glBindVertexArray(0)

        shaderProgram.unbind()
    }
}
```

Como puedes ver, en el constructor creamos dos instancias de `ShaderModuleData` (una para el *vertex shader* y la otra para el *fragment shader*) y creamos un programa *shader*. Definimos un método `cleanup` para liberar los recursos (en este caso el programa *shader*) y un método `render` que es el que realiza el dibujo. Este método comienza usando el programa *shader* llamando a su método `bind`. Luego, iteramos sobre las mallas almacenadas en la instancia de `Scene`, las vinculamos (llamando a la función `glBindVertexArray`) y dibujamos los vértices del VAO (llamando a la función `glDrawArrays`). Finalmente, desvinculamos el VAO y el programa *shader* para restaurar el estado.

Por último, solo necesitamos actualizar la clase `Render` para usar la clase `SceneRender`.

```kotlin
package org.lwjglb.engine.graph

import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL30.*
import org.lwjglb.engine.Window
import org.lwjglb.engine.scene.Scene

class Render {

    private val sceneRender: SceneRender

    init {
        GL.createCapabilities()
        sceneRender = SceneRender()
    }

    fun cleanup() {
        sceneRender.cleanup()
    }

    fun render(window: Window, scene: Scene) {
        ...
        glViewport(0, 0, window.width, window.height)
        sceneRender.render(scene)
    }
}
```

El método `render` comienza limpiando el *framebuffer* y ajustando el *viewport* (llamando al método `glViewport`) a las dimensiones de la ventana. Es decir, establecemos el área de renderizado con esas dimensiones (esto no necesita hacerse en cada fotograma, pero si queremos soportar el redimensionamiento de la ventana podemos hacerlo de esta manera para adaptarnos a posibles cambios en cada fotograma). Después de eso, simplemente invocamos el método `render` sobre la instancia de `SceneRender`. Y ¡eso es todo! Si seguiste los pasos cuidadosamente verás algo como esto:

![Juego del triángulo](assets/triangle_window.png)

¡Nuestro primer triángulo! Puede que pienses que esto no entrará en la lista de los diez mejores juegos, y tendrás toda la razón. También puedes pensar que ha sido demasiado trabajo para dibujar un triángulo aburrido. Pero ten en cuenta que estamos introduciendo conceptos clave y preparando la infraestructura base para hacer cosas más complejas. Por favor, ten paciencia y continúa leyendo.

[Siguiente capítulo](../chapter-04/chapter-04.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-03) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-03)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
