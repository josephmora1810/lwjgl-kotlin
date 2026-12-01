# Capítulo 04 - Renderizar un cuadrado

## Capítulo 04 - Más sobre renderizado

En este capítulo, seguiremos hablando sobre cómo OpenGL renderiza las cosas. Dibujaremos un cuadrado (quad) en lugar de un triángulo y asignaremos datos adicionales a la `Mesh`, como un color para cada vértice.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-04).

## Modificación de Mesh

Como dijimos al principio, queremos dibujar un cuadrado. Un cuadrado se puede construir utilizando dos triángulos, como se muestra en la siguiente figura.

![Coordenadas del cuadrado](assets/quad_coordinates.png)

Como puedes ver, cada uno de los dos triángulos está compuesto por tres vértices. El primero está formado por los vértices V1, V2 y V4 (el naranja), y el segundo está formado por los vértices V4, V2 y V3 (el verde). Los vértices se especifican en sentido antihorario, por lo que el arreglo de flotantes que se pasará será \[V1, V2, V4, V4, V2, V3]. Por lo tanto, los datos para esa forma podrían ser:

```kotlin
val positions = floatArrayOf(
    -0.5f,  0.5f, 0.0f,
    -0.5f, -0.5f, 0.0f,
     0.5f,  0.5f, 0.0f,
     0.5f,  0.5f, 0.0f,
    -0.5f, -0.5f, 0.0f,
     0.5f, -0.5f, 0.0f,
)
```

El código anterior todavía presenta algunos problemas. Estamos repitiendo coordenadas para representar el cuadrado. Estamos pasando las coordenadas V2 y V4 dos veces. Con esta forma pequeña puede que no parezca gran cosa, pero imagina un modelo 3D mucho más complejo. Estaríamos repitiendo las coordenadas muchas veces, como en la figura de abajo (donde un vértice puede ser compartido entre seis triángulos).

![Delfín](assets/dolphin.png)

Al final, necesitaríamos mucha más memoria debido a esa información duplicada. Pero el problema principal no es ese; el mayor problema es que estaremos repitiendo procesos en nuestros shaders para el mismo vértice. Aquí es donde los buffers de índices (Index Buffers) vienen al rescate. Para dibujar el cuadrado, solo necesitamos especificar cada vértice una vez, así: V1, V2, V3, V4. Cada vértice tiene una posición en el arreglo. V1 tiene la posición 0, V2 tiene la posición 1, etc.:

| V1 | V2 | V3 | V4 |
| -- | -- | -- | -- |
| 0  | 1  | 2  | 3  |

Luego especificamos el orden en que esos vértices deben dibujarse haciendo referencia a su posición:

| 0  | 1  | 3  | 3  | 1  | 2  |
| -- | -- | -- | -- | -- | -- |
| V1 | V2 | V4 | V4 | V2 | V3 |

Así que necesitamos modificar nuestra clase `Mesh` para aceptar otro parámetro, un arreglo de índices, y ahora el número de vértices a dibujar será la longitud de ese arreglo de índices. Ten en cuenta también que ahora solo estamos usando tres flotantes para representar la posición de un vértice, pero queremos asociar el color de cada uno. Por lo tanto, necesitamos modificar la clase `Mesh` así.

```kotlin
class Mesh(positions: FloatArray, colors: FloatArray, indices: IntArray) {
    ...
    init {
        numVertices = indices.size
        ...
        // VBO de color
        vboId = glGenBuffers()
        vboIdList.add(vboId)
        val colorsBuffer = MemoryUtil.memCallocFloat(colors.size)
        colorsBuffer.put(0, colors)
        glBindBuffer(GL_ARRAY_BUFFER, vboId)
        glBufferData(GL_ARRAY_BUFFER, colorsBuffer, GL_STATIC_DRAW)
        glEnableVertexAttribArray(1)
        glVertexAttribPointer(1, 3, GL_FLOAT, false, 0, 0)

        // VBO de índices
        vboId = glGenBuffers()
        vboIdList.add(vboId)
        val indicesBuffer = MemoryUtil.memCallocInt(indices.size)
        indicesBuffer.put(0, indices)
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, vboId)
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indicesBuffer, GL_STATIC_DRAW)
        ...
        MemoryUtil.memFree(colorsBuffer)
        MemoryUtil.memFree(indicesBuffer)
    }
    ...
}
```

Después de haber creado el VBO que almacena las posiciones, necesitamos crear otro VBO que contendrá los datos de color. Después de eso, creamos otro para los índices. El proceso de creación de ese VBO es similar a los anteriores, pero observa que el tipo ahora es `GL_ELEMENT_ARRAY_BUFFER`. Como estamos tratando con enteros, necesitamos crear un `IntBuffer` en lugar de un `FloatBuffer`. El VAO ahora contendrá tres VBOs: uno para posiciones, otro para colores y otro que contendrá los índices y que se usará para renderizar.

Después de eso, necesitamos cambiar la llamada de dibujo en la clase `SceneRender` para usar índices:

```kotlin
class SceneRender {
    ...
    fun render(scene: Scene) {
        ...
        scene.meshMap.values.forEach { mesh ->
            glBindVertexArray(mesh.vaoId)
            glDrawElements(GL_TRIANGLES, mesh.numVertices, GL_UNSIGNED_INT, 0)
        }
        ...
    }
    ...
}
```

Los parámetros del método `glDrawElements` son:

* mode: Especifica las primitivas para renderizar, triángulos en este caso. No hay cambios aquí.
* count: Especifica el número de elementos a renderizar.
* type: Especifica el tipo de valor en los datos de índices. En este caso, estamos usando enteros.
* indices: Especifica el desplazamiento (offset) a aplicar a los datos de índices para comenzar a renderizar.

Ahora simplemente podemos crear una nueva `Mesh` con los parámetros de vértice adicionales (colores) y los índices en la clase `Main`:

```kotlin
fun main() {
    ...
    val gameEng = Engine("chapter-04", Window.WindowOptions(), main)
    ...
}

class Main : IAppLogic {
    ...
    override fun init(window: Window, scene: Scene, render: Render) {
        val positions = floatArrayOf(
            -0.5f, 0.5f, 0.0f,
            -0.5f, -0.5f, 0.0f,
            0.5f, -0.5f, 0.0f,
            0.5f, 0.5f, 0.0f,
        )
        val colors = floatArrayOf(
            0.5f, 0.0f, 0.0f,
            0.0f, 0.5f, 0.0f,
            0.0f, 0.0f, 0.5f,
            0.0f, 0.5f, 0.5f,
        )
        val indices = intArrayOf(
            0, 1, 3, 3, 1, 2,
        )
        val mesh = Mesh(positions, colors, indices)
        scene.addMesh("quad", mesh)
    }
    ...
}
```

Ahora necesitamos modificar los shaders, no por los índices, sino para usar el color por vértice. El vertex shader (`scene.vert`) es así:

```glsl
#version 330

layout (location=0) in vec3 position;
layout (location=1) in vec3 color;

out vec3 outColor;

void main()
{
    gl_Position = vec4(position, 1.0);
    outColor = color;
}
```

En los parámetros de entrada, puedes ver que recibimos un nuevo `vec2` para el color, y simplemente lo devolvemos para usarlo en el fragment shader (`scene.frag`), que es así:

```glsl
#version 330

in  vec3 outColor;
out vec4 fragColor;

void main()
{
    fragColor = vec4(outColor, 1.0);
}
```

Usamos simplemente el parámetro de color de entrada para devolver el color del fragmento. Es importante notar que el valor del color se interpolará al usarlo en el fragment shader, por lo que el resultado se verá algo así:

![Cuadrado coloreado](assets/colored_quad.png)

[Siguiente capítulo](../chapter-05/chapter-05.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-04) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-04)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
