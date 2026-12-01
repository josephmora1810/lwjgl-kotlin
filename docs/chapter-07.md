# Capítulo 07 - Texturas

En este capítulo aprenderemos cómo cargar texturas, cómo se relacionan con un modelo y cómo utilizarlas en el proceso de renderizado

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-07).

## Carga de texturas

Una textura es una imagen que se mapea sobre un modelo para definir el color de sus píxeles. Puedes pensar en una textura como una piel que se envuelve alrededor de tu modelo 3D. Lo que haces es asignar puntos de la imagen de textura a los vértices de tu modelo. Con esa información, OpenGL es capaz de calcular el color que debe aplicar al resto de los píxeles basándose en la imagen de la textura.

![Mapeo de textura](assets/texture_mapping.png)

La imagen de la textura puede ser más grande o más pequeña que el modelo. OpenGL extrapolará el color si el píxel a procesar no puede mapearse a un punto específico de la textura. Puedes controlar esta extrapolación al crear una textura específica.

Para aplicar una textura a un modelo, debemos asignar coordenadas de textura a cada uno de nuestros vértices. El sistema de coordenadas de textura es un poco diferente al sistema de coordenadas de nuestro modelo. En primer lugar, tenemos una textura 2D, por lo que nuestras coordenadas solo tendrán dos componentes, x e y. Además, el origen está situado en la esquina superior izquierda de la imagen y el valor máximo de x o y es 1.

![Coordenadas de textura](assets/texture_coordinates.png)

¿Cómo relacionamos las coordenadas de textura con nuestras coordenadas de posición? Fácil, de la misma forma en que pasamos la información de color. Configuramos un VBO que contendrá una coordenada de textura por cada posición de vértice.

Así que empecemos a modificar la base de código para usar texturas en nuestro cubo 3D. El primer paso es cargar la imagen que se usará como textura. Para esta tarea, utilizaremos el wrapper de LWJGL para la librería [stb](https://github.com/nothings/stb). Para ello, primero debemos declarar esa dependencia, incluyendo los nativos en nuestro archivo `pom.xml`.

```xml
<dependency>
    <groupId>org.lwjgl</groupId>
    <artifactId>lwjgl-stb</artifactId>
    <version>${lwjgl.version}</version>
</dependency>
[...]
<dependency>
    <groupId>org.lwjgl</groupId>
    <artifactId>lwjgl-stb</artifactId>
    <version>${lwjgl.version}</version>
    <classifier>${native.target}</classifier>
    <scope>runtime</scope>
</dependency>
```

El primer paso que daremos será crear una nueva clase `Texture` que realizará todos los pasos necesarios para cargar una textura y se define así:

```kotlin
package org.lwjglb.engine.graph

import org.lwjgl.opengl.GL30.*
import org.lwjgl.stb.STBImage.*
import org.lwjgl.system.MemoryStack
import java.nio.ByteBuffer

class Texture {

    private var textureId = 0
    val texturePath: String

    constructor(width: Int, height: Int, buf: ByteBuffer) {
        this.texturePath = ""
        generateTexture(width, height, buf)
    }

    constructor(texturePath: String) {
        MemoryStack.stackPush().use { stack ->
            this.texturePath = texturePath
            val w = stack.mallocInt(1)
            val h = stack.mallocInt(1)
            val channels = stack.mallocInt(1)

            val buf = stbi_load(texturePath, w, h, channels, 4)
                ?: throw RuntimeException("Image file [$texturePath] not loaded: ${stbi_failure_reason()}")

            val width = w.get()
            val height = h.get()

            generateTexture(width, height, buf)

            stbi_image_free(buf)
        }
    }

    fun bind() {
        glBindTexture(GL_TEXTURE_2D, textureId)
    }

    fun cleanup() {
        glDeleteTextures(textureId)
    }

    private fun generateTexture(width: Int, height: Int, buf: ByteBuffer) {
        textureId = glGenTextures()

        glBindTexture(GL_TEXTURE_2D, textureId)
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST)
        glTexImage2D(
            GL_TEXTURE_2D, 0, GL_RGBA, width, height, 0,
            GL_RGBA, GL_UNSIGNED_BYTE, buf
        )
        glGenerateMipmap(GL_TEXTURE_2D)
    }
}
```

Lo primero que hacemos en el constructor es reservar `IntBuffer`s para que la librería devuelva el tamaño de la imagen y el número de canales. Luego, llamamos al método `stbi_load` para cargar efectivamente la imagen en un `ByteBuffer`. Este método requiere los siguientes parámetros:

* `filePath`: La ruta absoluta al archivo. La librería stb es nativa y no entiende nada sobre `CLASSPATH`. Por lo tanto, usaremos rutas normales del sistema de archivos.
* `width`: Ancho de la imagen. Se rellenará con el ancho de la imagen.
* `height`: Alto de la imagen. Se rellenará con el alto de la imagen.
* `channels`: Los canales de la imagen.
* `desired_channels`: Los canales deseados de la imagen. Pasamos 4 (RGBA).

Algo importante a recordar es que OpenGL, por razones históricas, requiere que las imágenes de textura tengan un tamaño (número de téxeles en cada dimensión) que sea potencia de dos (2, 4, 8, 16, ....). Creo que esto ya no es obligatorio en los controladores modernos de OpenGL, pero si tienes algún problema puedes intentar modificar las dimensiones. Los téxeles son a las texturas lo que los píxeles son a las imágenes.

El siguiente paso es subir la textura a la GPU. Esto se hará en el método `generateTexture`. En primer lugar, debemos crear un nuevo identificador de textura (llamando a la función `glGenTextures`). Después, debemos enlazar esa textura (llamando a `glBindTexture`). Luego, tenemos que indicar a OpenGL cómo desempaquetar nuestros bytes RGBA. Como cada componente ocupa un byte, simplemente usamos `GL_UNPACK_ALIGNMENT` en la función `glPixelStorei`. Finalmente, cargamos los datos de la textura llamando a `glTexImage2D`.

El método `glTexImage2D` tiene los siguientes parámetros:

* `target`: Especifica la textura de destino (su tipo). En este caso: `GL_TEXTURE_2D`.
* `level`: Especifica el número de nivel de detalle. El nivel 0 es el nivel de la imagen base. El nivel n es la enésima imagen de reducción mipmap. Más sobre esto más adelante.
* `internal format`: Especifica el número de componentes de color en la textura.
* `width`: Especifica el ancho de la imagen de textura.
* `height`: Especifica el alto de la imagen de textura.
* `border`: Este valor debe ser cero.
* `format`: Especifica el formato de los datos de píxeles: RGBA en este caso.
* `type`: Especifica el tipo de dato de los datos de píxeles. Estamos usando bytes sin signo para esto.
* `data`: El búfer que almacena nuestros datos.

Después de eso, al llamar a la función `glTexParameteri`, básicamente indicamos que cuando se dibuja un píxel sin una asociación directa uno a uno con una coordenada de textura, escogerá el punto de coordenada de textura más cercano. Después, generamos un mipmap. Un mipmap es un conjunto de imágenes de resolución decreciente generadas a partir de una textura de alto detalle. Estas imágenes de menor resolución se utilizarán automáticamente cuando nuestro objeto se escale. Hacemos esto al llamar a la función `glGenerateMipmap`. Y eso es todo, hemos cargado correctamente nuestra textura. Ahora necesitamos usarla.

Ahora crearemos una caché de texturas. Es muy frecuente que los modelos reutilicen la misma textura; por lo tanto, en lugar de cargar la misma textura varias veces, almacenaremos en caché las texturas ya cargadas para cargar cada textura una sola vez. Esto será controlado por la clase `TextureCache`:

```kotlin
package org.lwjglb.engine.graph

class TextureCache {

    private val textureMap: MutableMap<String, Texture> = HashMap()

    init {
        textureMap[DEFAULT_TEXTURE] = Texture(DEFAULT_TEXTURE)
    }

    fun cleanup() {
        textureMap.values.forEach(Texture::cleanup)
    }

    fun createTexture(texturePath: String): Texture {
        return textureMap.computeIfAbsent(texturePath) { Texture(it) }
    }

    fun getTexture(texturePath: String?): Texture {
        var texture: Texture? = null
        if (texturePath != null) {
            texture = textureMap[texturePath]
        }
        if (texture == null) {
            texture = textureMap[DEFAULT_TEXTURE]
        }
        return texture!!
    }

    companion object {
        const val DEFAULT_TEXTURE = "resources/models/default/default_texture.png"
    }
}
```

Como puedes ver, simplemente almacenamos las texturas cargadas en un `Map` y devolvemos una textura por defecto en caso de que la ruta de textura sea nula (modelos sin texturas). La textura por defecto es simplemente una imagen negra; para los modelos que definen colores en lugar de texturas, podemos combinar tanto la textura por defecto como el modelo en el fragment shader. La instancia de la clase `TextureCache` se almacenará en la clase `Scene`:

```kotlin
class Scene(width: Int, height: Int) {
    ...
    val textureCache: TextureCache
    ...
    init {
        ...
        textureCache = TextureCache()
    }
    ...
}
```

Ahora necesitamos cambiar la forma en que definimos los modelos para añadir soporte para texturas. Para ello (y para prepararnos para los modelos más complejos que vamos a cargar en capítulos futuros), introduciremos una nueva clase llamada `Material`. Esta clase contendrá la ruta de la textura y una lista de instancias de `Mesh`. Por lo tanto, asociaremos las instancias de `Model` con una `List` de `Material` en lugar de `Mesh`. En capítulos futuros, los materiales podrán contener otras propiedades, como colores difusos o especulares.

La clase `Material` se define así:

```kotlin
package org.lwjglb.engine.graph

class Material {

    val meshList: MutableList<Mesh> = ArrayList()
    var texturePath: String? = null

    fun cleanup() {
        meshList.forEach(Mesh::cleanup)
    }
}
```

Como puedes ver, las instancias de `Mesh` están ahora bajo la clase `Material`. Por lo tanto, necesitamos modificar la clase `Model` de esta manera:

```kotlin
package org.lwjglb.engine.graph

import org.lwjglb.engine.scene.Entity

class Model(
    val id: String,
    val materialList: List<Material>
) {
    val entitiesList: MutableList<Entity> = ArrayList()

    fun cleanup() {
        materialList.forEach(Material::cleanup)
    }
}
```

Como dijimos antes, necesitamos pasar las coordenadas de textura como otro VBO. Así que modificaremos nuestra clase `Mesh` para que acepte un array de floats que contenga coordenadas de textura en lugar de colores. La clase `Mesh` se modifica así:

```kotlin
class Mesh(positions: FloatArray, textCoords: FloatArray, indices: IntArray) {
    ...
    init {
        numVertices = indices.size
        vboIdList = ArrayList()

        vaoId = glGenVertexArrays()
        glBindVertexArray(vaoId)

        // VBO de posiciones
        var vboId = glGenBuffers()
        vboIdList.add(vboId)
        val positionsBuffer = MemoryUtil.memCallocFloat(positions.size)
        positionsBuffer.put(0, positions)
        glBindBuffer(GL_ARRAY_BUFFER, vboId)
        glBufferData(GL_ARRAY_BUFFER, positionsBuffer, GL_STATIC_DRAW)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 0, 0)

        // VBO de coordenadas de textura
        vboId = glGenBuffers()
        vboIdList.add(vboId)
        val textCoordsBuffer = MemoryUtil.memCallocFloat(textCoords.size)
        textCoordsBuffer.put(0, textCoords)
        glBindBuffer(GL_ARRAY_BUFFER, vboId)
        glBufferData(GL_ARRAY_BUFFER, textCoordsBuffer, GL_STATIC_DRAW)
        glEnableVertexAttribArray(1)
        glVertexAttribPointer(1, 2, GL_FLOAT, false, 0, 0)

        // VBO de índices
        vboId = glGenBuffers()
        vboIdList.add(vboId)
        val indicesBuffer = MemoryUtil.memCallocInt(indices.size)
        indicesBuffer.put(0, indices)
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, vboId)
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indicesBuffer, GL_STATIC_DRAW)

        glBindBuffer(GL_ARRAY_BUFFER, 0)
        glBindVertexArray(0)

        MemoryUtil.memFree(positionsBuffer)
        MemoryUtil.memFree(textCoordsBuffer)
        MemoryUtil.memFree(indicesBuffer)
    }
    ...
}
```

## Uso de las texturas

Ahora necesitamos usar la textura en nuestros shaders. En el vertex shader, hemos cambiado el segundo parámetro de entrada (anteriormente `outColor`, ahora `outTexCoord`) de `vec3` a `vec2`. El vertex shader, al igual que en el caso del color, simplemente pasa las coordenadas de textura para que las use el fragment shader.

```glsl
#version 330

layout (location=0) in vec3 position;
layout (location=1) in vec2 texCoord;

out vec2 outTextCoord;

uniform mat4 projectionMatrix;
uniform mat4 modelMatrix;

void main()
{
    gl_Position = projectionMatrix * modelMatrix * vec4(position, 1.0);
    outTextCoord = texCoord;
}
```

En el fragment shader, debemos usar las coordenadas de textura para establecer los colores de los píxeles muestreando una textura (a través de un uniform `sampler2D`)

```glsl
#version 330

in vec2 outTextCoord;

out vec4 fragColor;

uniform sampler2D txtSampler;

void main()
{
    fragColor = texture(txtSampler, outTextCoord);
}
```

Veremos ahora cómo se utiliza todo esto en la clase `SceneRender`. Primero, necesitamos crear un nuevo uniform para el muestreador de textura.

```kotlin
class SceneRender {
    ...
    private fun createUniforms() {
        ...
        uniformsMap.createUniform("txtSampler")
    }
    ...
}
```

Ahora podemos usar la textura en el proceso de renderizado:

```kotlin
class SceneRender {
    ...
    fun render(scene: Scene) {
        shaderProgram.bind()

        uniformsMap.setUniform("projectionMatrix", scene.projection.projMatrix)

        uniformsMap.setUniform("txtSampler", 0)

        val models = scene.modelMap.values
        val textureCache = scene.textureCache
        for (model in models) {
            val entities = model.entitiesList

            for (material in model.materialList) {
                val texture = textureCache.getTexture(material.texturePath)
                glActiveTexture(GL_TEXTURE0)
                texture.bind()

                for (mesh in material.meshList) {
                    glBindVertexArray(mesh.vaoId)
                    for (entity in entities) {
                        uniformsMap.setUniform("modelMatrix", entity.modelMatrix)
                        glDrawElements(GL_TRIANGLES, mesh.numVertices, GL_UNSIGNED_INT, 0)
                    }
                }
            }
        }

        glBindVertexArray(0)

        shaderProgram.unbind()
    }
}
```

Como puedes ver, primero establecemos el uniform del muestreador de textura al valor `0`. Expliquemos por qué hacemos esto. Una tarjeta gráfica tiene varios espacios o ranuras para almacenar texturas. Cada uno de estos espacios se llama unidad de textura. Cuando trabajamos con texturas debemos establecer la unidad de textura con la que queremos trabajar. En este caso, estamos usando solo una textura, por lo que usaremos la unidad de textura `0`. El uniform tiene tipo `sampler2D` y contendrá el valor de la unidad de textura con la que queremos trabajar. Al iterar sobre los modelos y materiales, obtenemos de la caché la textura asociada a cada material, activamos la unidad de textura llamando a la función `glActiveTexture` con el parámetro `GL_TEXTURE0`, y enlazamos la unidad de textura y el identificador de la textura.

También necesitamos modificar la clase `UniformsMap` para añadir un nuevo método que acepte un entero para configurar el valor del muestreador. Este método también se llamará `setUniform`, pero en su lugar aceptará el nombre del uniform y un valor entero. Como vamos a repetir algo de código entre el método `setUniform` usado para configurar matrices y este nuevo, extraeremos la parte del código que obtiene la ubicación del uniform a un nuevo método llamado `getUniformLocation`. Los cambios en la clase `UniformsMap` se muestran a continuación:

```kotlin
class UniformsMap {
    ...
    private fun getUniformLocation(uniformName: String): Int {
        return uniforms[uniformName]
            ?: throw RuntimeException("Could not find uniform [$uniformName]")
    }

    fun setUniform(uniformName: String, value: Int) {
        glUniform1i(getUniformLocation(uniformName), value)
    }

    fun setUniform(uniformName: String, value: Matrix4f) {
        MemoryStack.stackPush().use { stack ->
            glUniformMatrix4fv(getUniformLocation(uniformName), false, value.get(stack.mallocFloat(16)))
        }
    }
    ...
}
```

Ahora mismo acabamos de modificar nuestra base de código para soportar texturas. Ahora necesitamos configurar las coordenadas de textura para nuestro cubo 3D. Nuestro archivo de imagen de textura será algo como esto:

![Textura del cubo](assets/cube_texture.png)

En nuestro modelo 3D tenemos ocho vértices. Veamos cómo se puede hacer esto. Definamos primero las coordenadas de textura de la cara frontal para cada vértice.

![Coordenadas de textura de la cara frontal](assets/cube_texture_front_face.png)

| Vértice | Coordenada de textura |
| ------- | --------------------- |
| V0      | (0.0, 0.0)            |
| V1      | (0.0, 0.5)            |
| V2      | (0.5, 0.5)            |
| V3      | (0.5, 0.0)            |

Ahora, definamos el mapeo de textura de la cara superior.

![Coordenadas de textura de la cara superior](assets/cube_texture_top_face.png)

| Vértice | Coordenada de textura |
| ------- | --------------------- |
| V4      | (0.0, 0.5)            |
| V5      | (0.5, 0.5)            |
| V0      | (0.0, 1.0)            |
| V3      | (0.5, 1.0)            |

Como puedes ver, tenemos un problema. Necesitamos configurar diferentes coordenadas de textura para los mismos vértices (V0 y V3). ¿Cómo podemos resolver esto? Cada vez que necesitemos mapear un nuevo conjunto de coordenadas de textura a un vértice existente, debemos crear otro vértice con el mismo conjunto de coordenadas de vértice. Para la cara superior, necesitamos repetir los cuatro vértices y asignarles las coordenadas de textura correctas.

Dado que las caras frontal, trasera y laterales utilizan la misma textura, no necesitamos repetir todos estos vértices. La definición completa del código fuente utilizó un total de 20 vértices en comparación con los 8 originales.

En los próximos capítulos, aprenderemos cómo cargar modelos generados por herramientas de modelado 3D. De ese modo, no tendremos que definir a mano las posiciones y coordenadas de textura (lo cual, por cierto, sería poco práctico para modelos más complejos).

Solo necesitamos modificar el método `init` en la clase `Main` para definir las coordenadas de textura y cargar los datos de la textura:

```kotlin
fun main() {
    ...
    val gameEng = Engine("chapter-07", Window.WindowOptions(), main)
    ...
}

class Main : IAppLogic {
    ...
    override fun init(window: Window, scene: Scene, render: Render) {
        val positions = floatArrayOf(
            // V0
            -0.5f, 0.5f, 0.5f,
            // V1
            -0.5f, -0.5f, 0.5f,
            // V2
            0.5f, -0.5f, 0.5f,
            // V3
            0.5f, 0.5f, 0.5f,
            // V4
            -0.5f, 0.5f, -0.5f,
            // V5
            0.5f, 0.5f, -0.5f,
            // V6
            -0.5f, -0.5f, -0.5f,
            // V7
            0.5f, -0.5f, -0.5f,

            // Para las coordenadas de textura de la cara superior
            // V8: V4 repetido
            -0.5f, 0.5f, -0.5f,
            // V9: V5 repetido
            0.5f, 0.5f, -0.5f,
            // V10: V0 repetido
            -0.5f, 0.5f, 0.5f,
            // V11: V3 repetido
            0.5f, 0.5f, 0.5f,

            // Para las coordenadas de textura de la cara derecha
            // V12: V3 repetido
            0.5f, 0.5f, 0.5f,
            // V13: V2 repetido
            0.5f, -0.5f, 0.5f,

            // Para las coordenadas de textura de la cara izquierda
            // V14: V0 repetido
            -0.5f, 0.5f, 0.5f,
            // V15: V1 repetido
            -0.5f, -0.5f, 0.5f,

            // Para las coordenadas de textura de la cara inferior
            // V16: V6 repetido
            -0.5f, -0.5f, -0.5f,
            // V17: V7 repetido
            0.5f, -0.5f, -0.5f,
            // V18: V1 repetido
            -0.5f, -0.5f, 0.5f,
            // V19: V2 repetido
            0.5f, -0.5f, 0.5f,
        )
        val textCoords = floatArrayOf(
            0.0f, 0.0f,
            0.0f, 0.5f,
            0.5f, 0.5f,
            0.5f, 0.0f,

            0.0f, 0.0f,
            0.5f, 0.0f,
            0.0f, 0.5f,
            0.5f, 0.5f,

            // Para las coordenadas de textura de la cara superior
            0.0f, 0.5f,
            0.5f, 0.5f,
            0.0f, 1.0f,
            0.5f, 1.0f,

            // Para las coordenadas de textura de la cara derecha
            0.0f, 0.0f,
            0.0f, 0.5f,

            // Para las coordenadas de textura de la cara izquierda
            0.5f, 0.0f,
            0.5f, 0.5f,

            // Para las coordenadas de textura de la cara inferior
            0.5f, 0.0f,
            1.0f, 0.0f,
            0.5f, 0.5f,
            1.0f, 0.5f,
        )
        val indices = intArrayOf(
            // Cara frontal
            0, 1, 3, 3, 1, 2,
            // Cara superior
            8, 10, 11, 9, 8, 11,
            // Cara derecha
            12, 13, 7, 5, 12, 7,
            // Cara izquierda
            14, 15, 6, 4, 14, 6,
            // Cara inferior
            16, 18, 19, 17, 16, 19,
            // Cara trasera
            4, 6, 7, 5, 4, 7,
        )
        val texture = scene.textureCache.createTexture("resources/models/cube/cube.png")
        val material = Material()
        material.texturePath = texture.texturePath
        val materialList = ArrayList<Material>()
        materialList.add(material)

        val mesh = Mesh(positions, textCoords, indices)
        material.meshList.add(mesh)
        val cubeModel = Model("cube-model", materialList)
        scene.addModel(cubeModel)

        cubeEntity = Entity("cube-entity", cubeModel.id)
        cubeEntity.setPosition(0f, 0f, -2f)
        scene.addEntity(cubeEntity)
    }
```

El resultado final es así.

![Cubo con textura](assets/cube_with_texture.png)

[Siguiente capítulo](../chapter-08/chapter-08.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-07) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-07)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
