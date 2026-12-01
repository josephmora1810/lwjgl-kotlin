# Capítulo 09 - Carga de modelos más complejos: Assimp

La capacidad de cargar modelos 3D complejos en diferentes formatos es crucial para escribir un juego. La tarea de escribir analizadores sintácticos (*parsers*) para algunos de ellos requeriría mucho trabajo. Incluso dar soporte a un único formato puede consumir mucho tiempo. Afortunadamente, la biblioteca [Assimp](http://assimp.sourceforge.net/) ya puede utilizarse para analizar muchos formatos 3D comunes. Es una biblioteca en C/C++ que permite cargar modelos estáticos y animados en una gran variedad de formatos. LWJGL proporciona los enlaces (*bindings*) para utilizarla desde código Kotlin/Java. En este capítulo explicaremos cómo se puede utilizar.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-09).

## Cargador de modelos

Lo primero es añadir las dependencias de Maven de Assimp al archivo `pom.xml` del proyecto. Necesitamos añadir las dependencias de tiempo de compilación y de tiempo de ejecución.

```xml
<dependency>
    <groupId>org.lwjgl</groupId>
    <artifactId>lwjgl-assimp</artifactId>
    <version>${lwjgl.version}</version>
</dependency>
<dependency>
    <groupId>org.lwjgl</groupId>
    <artifactId>lwjgl-assimp</artifactId>
    <version>${lwjgl.version}</version>
    <classifier>${native.target}</classifier>
    <scope>runtime</scope>
</dependency>
```

Una vez configuradas las dependencias, crearemos un nuevo objeto llamado `ModelLoader` que se utilizará para cargar modelos con Assimp. Este define dos métodos públicos:

```kotlin
package org.lwjglb.engine.scene

import org.joml.Vector4f
import org.lwjgl.PointerBuffer
import org.lwjgl.assimp.*
import org.lwjgl.assimp.Assimp.*
import org.lwjgl.system.MemoryStack
import org.lwjglb.engine.graph.*
import java.io.File
import java.nio.IntBuffer

object ModelLoader {

    fun loadModel(modelId: String, modelPath: String, textureCache: TextureCache): Model {
        return loadModel(
            modelId, modelPath, textureCache,
            aiProcess_GenSmoothNormals or aiProcess_JoinIdenticalVertices or
                aiProcess_Triangulate or aiProcess_FixInfacingNormals or aiProcess_CalcTangentSpace or
                aiProcess_LimitBoneWeights or aiProcess_PreTransformVertices
        )
    }

    fun loadModel(modelId: String, modelPath: String, textureCache: TextureCache, flags: Int): Model {
        ...
    }
    ...
}
```

Ambos métodos reciben los siguientes argumentos:

* `modelId`: Un identificador único para el modelo que se va a cargar.

* `modelPath`: La ruta al archivo donde se encuentra el modelo. Se trata de una ruta de archivo normal, no una ruta relativa al CLASSPATH, porque Assimp puede necesitar cargar archivos adicionales y utilizar la misma ruta base que `modelPath` (por ejemplo, archivos de materiales para archivos Wavefront OBJ). Si empaquetas tus recursos dentro de un archivo JAR, Assimp no podrá importarlo, por lo que debe ser una ruta del sistema de archivos. Al cargar texturas usaremos `modelPath` para obtener el directorio base donde se encuentra el modelo y cargar las texturas desde allí (sobrescribiendo cualquier ruta definida en el modelo). Hacemos esto porque algunos modelos contienen rutas absolutas a carpetas locales del equipo donde se desarrolló el modelo, las cuales, obviamente, no son accesibles.

* `textureCache`: Una referencia a la caché de texturas para evitar cargar la misma textura múltiples veces.

El segundo método tiene un argumento adicional llamado `flags`. Este parámetro permite ajustar el proceso de carga. El primer método invoca al segundo y le pasa algunos valores que resultan útiles en la mayoría de las situaciones:

* `aiProcess_JoinIdenticalVertices`: Este indicador (*flag*) reduce el número de vértices utilizados, identificando aquellos que pueden reutilizarse entre caras.

* `aiProcess_Triangulate`: El modelo puede utilizar *quads* u otras geometrías para definir sus elementos. Dado que solo trabajamos con triángulos, debemos usar este indicador para dividir todas las caras en triángulos (si es necesario).

* `aiProcess_FixInfacingNormals`: Este indicador intenta invertir las normales que puedan apuntar hacia el interior.

* `aiProcess_CalcTangentSpace`: Usaremos este parámetro al implementar las luces, pero básicamente calcula las tangentes y bitangentes utilizando la información de las normales.

* `aiProcess_LimitBoneWeights`: Usaremos este parámetro al implementar animaciones, pero básicamente limita el número de pesos que afectan a un único vértice.

* `aiProcess_PreTransformVertices`: Este indicador realiza ciertas transformaciones sobre los datos cargados para que el modelo quede situado en el origen y las coordenadas se corrijan para coincidir con el sistema de coordenadas de OpenGL. Si tienes problemas con modelos que aparecen rotados, asegúrate de usar este indicador. Importante: no uses este indicador si tu modelo utiliza animaciones, ya que eliminará esa información.

Hay muchos otros indicadores que se pueden usar; puedes consultarlos en la documentación de LWJGL o de Assimp.

Volvamos al segundo método. Lo primero que hacemos es invocar al método `aiImportFile` para cargar el modelo con los indicadores seleccionados.

```kotlin
object ModelLoader {
    ...
    fun loadModel(modelId: String, modelPath: String, textureCache: TextureCache, flags: Int): Model {
        val file = File(modelPath)
        if (!file.exists()) {
            throw RuntimeException("Model path does not exist [$modelPath]")
        }
        val modelDir = file.parent

        val aiScene = aiImportFile(modelPath, flags)
            ?: throw RuntimeException("Error loading model [modelPath: $modelPath]")
        ...
    }
    ...
}
```

El resto del código del método es el siguiente:

```kotlin
object ModelLoader {
    ...
    fun loadModel(modelId: String, modelPath: String, textureCache: TextureCache, flags: Int): Model {
        ...
        val numMaterials = aiScene.mNumMaterials()
        val materialList = mutableListOf<Material>()
        val aiMaterials = aiScene.mMaterials()!!
        for (i in 0 until numMaterials) {
            val aiMaterial = AIMaterial.create(aiMaterials.get(i))
            materialList.add(processMaterial(aiMaterial, modelDir, textureCache))
        }

        val numMeshes = aiScene.mNumMeshes()
        val aiMeshes = aiScene.mMeshes()!!
        val defaultMaterial = Material()
        for (i in 0 until numMeshes) {
            val aiMesh = AIMesh.create(aiMeshes.get(i))
            val mesh = processMesh(aiMesh)
            val materialIdx = aiMesh.mMaterialIndex()
            val material = if (materialIdx >= 0 && materialIdx < materialList.size) {
                materialList[materialIdx]
            } else {
                defaultMaterial
            }
            material.meshList.add(mesh)
        }

        if (defaultMaterial.meshList.isNotEmpty()) {
            materialList.add(defaultMaterial)
        }

        return Model(modelId, materialList)
    }
    ...
}
```

Procesamos los materiales contenidos en el modelo. Los materiales definen el color y las texturas que utilizarán las mallas que componen el modelo. Luego procesamos las diferentes mallas. Un modelo puede definir varias mallas y cada una de ellas puede usar uno de los materiales definidos para el modelo. Por eso procesamos las mallas después de los materiales y las vinculamos a ellos, para evitar repetir llamadas de enlace (*binding*) al renderizar.

Si examinas el código anterior verás que muchas de las llamadas a la biblioteca Assimp devuelven instancias de `PointerBuffer`. Puedes pensar en ellas como punteros de C: simplemente apuntan a una región de memoria que contiene datos. Necesitas saber de antemano el tipo de datos que contienen para poder procesarlos. En el caso de los materiales, iteramos sobre ese búfer creando instancias de la clase `AIMaterial`. En el segundo caso, iteramos sobre el búfer que contiene los datos de las mallas creando instancias de la clase `AIMesh`.

Examinemos el método `processMaterial`.

```kotlin
object ModelLoader {
    ...
    private fun processMaterial(aiMaterial: AIMaterial, modelDir: String?, textureCache: TextureCache): Material {
        val material = Material()
        MemoryStack.stackPush().use { stack ->
            val color = AIColor4D.create()

            val result = aiGetMaterialColor(
                aiMaterial, AI_MATKEY_COLOR_DIFFUSE, aiTextureType_NONE, 0,
                color
            )
            if (result == aiReturn_SUCCESS) {
                material.diffuseColor = Vector4f(color.r(), color.g(), color.b(), color.a())
            }

            val aiTexturePath = AIString.calloc(stack)
            aiGetMaterialTexture(
                aiMaterial, aiTextureType_DIFFUSE, 0, aiTexturePath, null as IntBuffer?,
                null, null, null, null, null
            )
            val texturePath = aiTexturePath.dataString()
            if (texturePath != null && texturePath.isNotEmpty()) {
                material.texturePath = modelDir + File.separator + File(texturePath).name
                textureCache.createTexture(material.texturePath)
                material.diffuseColor = Material.DEFAULT_COLOR
            }

            return material
        }
    }
    ...
}
```

Primero obtenemos el color del material, en este caso el color difuso (estableciendo el indicador `AI_MATKEY_COLOR_DIFFUSE`). Existen muchos tipos diferentes de colores que utilizaremos al aplicar luces; por ejemplo, tenemos difuso, ambiental (para la luz ambiental), especular (para el factor especular de las luces, etc.). Después de eso, comprobamos si el material define una textura o no. Si es así, es decir, si hay una ruta de textura, almacenamos dicha ruta y delegamos la creación de la textura en la clase `TextureCache`, como en ejemplos anteriores. En este caso, si el material define una textura establecemos el color difuso a un valor por defecto, que es el negro. Al hacer esto podremos utilizar ambos valores, color difuso y textura, sin comprobar si hay una textura o no. Si el modelo no define una textura utilizaremos una textura negra por defecto que puede combinarse con el color del material.

El método `processMesh` se define así.

```kotlin
object ModelLoader {
    ...
    private fun processMesh(aiMesh: AIMesh): Mesh {
        val vertices = processVertices(aiMesh)
        var textCoords = processTextCoords(aiMesh)
        val indices = processIndices(aiMesh)

        // Puede que las coordenadas de textura no se hayan rellenado. Necesitamos al menos los espacios vacíos
        if (textCoords.isEmpty()) {
            val numElements = (vertices.size / 3) * 2
            textCoords = FloatArray(numElements)
        }

        return Mesh(vertices, textCoords, indices)
    }
    ...
}
```

Una `Mesh` se define mediante un conjunto de posiciones de vértices, coordenadas de textura e índices. Cada uno de estos elementos se procesa en los métodos `processVertices`, `processTextCoords` y `processIndices`. Después de procesar todos esos datos comprobamos si se han definido coordenadas de textura. Si no es así, simplemente asignamos un conjunto de coordenadas de textura a `0.0f` para garantizar la consistencia del VAO.

Los métodos `processXXX` son muy sencillos; simplemente invocan el método correspondiente sobre la instancia de `AIMesh` que devuelve los datos deseados y los almacenan en un arreglo:

```kotlin
object ModelLoader {
    ...
    private fun processIndices(aiMesh: AIMesh): IntArray {
        val indices = mutableListOf<Int>()
        val numFaces = aiMesh.mNumFaces()
        val aiFaces = aiMesh.mFaces()
        for (i in 0 until numFaces) {
            val aiFace = aiFaces.get(i)
            val buffer = aiFace.mIndices()
            while (buffer.remaining() > 0) {
                indices.add(buffer.get())
            }
        }
        return indices.toIntArray()
    }
    ...
    private fun processTextCoords(aiMesh: AIMesh): FloatArray {
        val buffer = aiMesh.mTextureCoords(0) ?: return floatArrayOf()
        val data = FloatArray(buffer.remaining() * 2)
        var pos = 0
        while (buffer.remaining() > 0) {
            val textCoord = buffer.get()
            data[pos++] = textCoord.x()
            data[pos++] = 1 - textCoord.y()
        }
        return data
    }

    private fun processVertices(aiMesh: AIMesh): FloatArray {
        val buffer = aiMesh.mVertices()
        val data = FloatArray(buffer.remaining() * 3)
        var pos = 0
        while (buffer.remaining() > 0) {
            val textCoord = buffer.get()
            data[pos++] = textCoord.x()
            data[pos++] = textCoord.y()
            data[pos++] = textCoord.z()
        }
        return data
    }
}
```

Puedes ver que obtenemos un búfer con los vértices invocando el método `mVertices`. Simplemente los procesamos para crear un arreglo de flotantes que contiene las posiciones de los vértices. Dado que el método devuelve directamente un búfer, podrías pasar esa información directamente a los métodos de OpenGL que crean vértices. No lo hacemos de esa forma por dos razones. La primera es intentar reducir en la medida de lo posible las modificaciones sobre la base de código. La segunda es que, al cargar los datos en una estructura intermedia, puedes realizar tareas de posprocesamiento e incluso depurar el proceso de carga.

Si quieres un ejemplo del enfoque mucho más eficiente, es decir, pasar directamente los búferes a OpenGL, puedes consultar este [ejemplo](https://github.com/LWJGL/lwjgl3-demos/blob/master/src/org/lwjgl/demo/opengl/assimp/WavefrontObjDemo.java).

## Uso de los modelos

Necesitamos modificar la clase `Material` para añadir soporte para el color difuso:

```kotlin
class Material {

    var diffuseColor: Vector4f = DEFAULT_COLOR
    ...

    companion object {
        val DEFAULT_COLOR = Vector4f(0.0f, 0.0f, 0.0f, 1.0f)
    }
}
```

En la clase `SceneRender`, necesitamos crear, y configurar adecuadamente durante el renderizado, el color difuso del material:

```kotlin
class SceneRender {
    ...
    private fun createUniforms() {
        ...
        uniformsMap.createUniform("material.diffuse")
    }

    fun render(scene: Scene) {
        ...
        for (model in models) {
            val entities = model.entitiesList

            for (material in model.materialList) {
                uniformsMap.setUniform("material.diffuse", material.diffuseColor)
                ...
            }
        }
        ...
    }
    ...
}
```

Como puedes ver, estamos usando un nombre un tanto peculiar para el *uniform*, con un `.` en el nombre. Esto se debe a que usaremos estructuras en el *shader*. Con las estructuras podemos agrupar varios tipos en uno solo combinado. Puedes verlo en el *fragment shader*:

```glsl
#version 330

in vec2 outTextCoord;

out vec4 fragColor;

struct Material
{
    vec4 diffuse;
};

uniform sampler2D txtSampler;
uniform Material material;

void main()
{
    fragColor = texture(txtSampler, outTextCoord) + material.diffuse;
}
```

También necesitaremos añadir un nuevo método a la clase `UniformsMap` para dar soporte al paso de valores `Vector4f`:

```kotlin
class UniformsMap {
    ...
    fun setUniform(uniformName: String, value: Vector4f) {
        glUniform4f(getUniformLocation(uniformName), value.x, value.y, value.z, value.w)
    }
}
```

Por último, necesitamos modificar la clase `Main` para utilizar `ModelLoader` al cargar modelos:

```kotlin
fun main() {
    ...
    val gameEng = Engine("chapter-09", Window.WindowOptions(), main)
    ...
}

class Main : IAppLogic {
    ...
    override fun init(window: Window, scene: Scene, render: Render) {
        val cubeModel = ModelLoader.loadModel(
            "cube-model", "resources/models/cube/cube.obj",
            scene.textureCache
        )
        scene.addModel(cubeModel)

        cubeEntity = Entity("cube-entity", cubeModel.id)
        cubeEntity.setPosition(0f, 0f, -2f)
        scene.addEntity(cubeEntity)
    }
    ...
}
```

Como puedes ver, el método `init` se ha simplificado mucho; ya no hay datos del modelo incrustados en el código. Ahora estamos usando un modelo de cubo que utiliza el formato Wavefront. Puedes localizar los archivos del modelo en la carpeta `resources\models\cube`. Allí encontrarás los siguientes archivos:

* `cube.obj`: El archivo principal del modelo. De hecho, es un formato basado en texto, por lo que puedes abrirlo y ver cómo se definen los vértices, índices y coordenadas de textura, y cómo se unen definiendo caras. También contiene una referencia a un archivo de material.

* `cube.mtl`: El archivo de material; define colores y texturas.

* `cube.png`: El archivo de textura del modelo.

Finalmente, añadiremos otra característica para optimizar el renderizado. Reduciremos la cantidad de datos que se renderizan aplicando el descarte de caras (*face culling*). Como bien sabes, un cubo está formado por seis caras y estamos renderizando las seis caras aunque no sean visibles. Puedes comprobarlo si haces zoom hacia el interior de un cubo: verás su interior.

Las caras que no se pueden ver deberían descartarse de inmediato, y esto es precisamente lo que hace el *face culling*. De hecho, en un cubo solo puedes ver 3 caras al mismo tiempo, así que podemos descartar la mitad de las caras simplemente aplicando *face culling* (esto solo será válido si tu juego no requiere adentrarse en el interior de un modelo).

Para cada triángulo, el *face culling* comprueba si está orientado hacia nosotros y descarta los que no apuntan en esa dirección. Pero, ¿cómo sabemos si un triángulo está orientado hacia nosotros o no? Pues bien, la forma en que OpenGL hace esto es mediante el orden de enrollamiento (*winding order*) de los vértices que componen un triángulo.

Recuerda de los primeros capítulos que podemos definir los vértices de un triángulo en sentido horario o antihorario. En OpenGL, por defecto, los triángulos que están en sentido antihorario miran hacia el espectador y los triángulos en sentido horario miran hacia atrás. La clave aquí es que este orden se comprueba durante el renderizado teniendo en cuenta el punto de vista. Así, un triángulo que se ha definido en sentido antihorario puede interpretarse, en tiempo de renderizado, como definido en sentido horario debido al punto de vista.

Habilitaremos el *face culling* en la clase `Render`:

```kotlin
class Render {
    ...
    init {
        ...
        glEnable(GL_CULL_FACE)
        glCullFace(GL_BACK)
        ...
    }
    ...
}
```

La primera línea habilitará el descarte de caras (*face culling*) y la segunda línea indica que las caras que miran hacia atrás deben ser descartadas (eliminadas).

Si ejecutas el ejemplo verás el mismo resultado que en el capítulo anterior; sin embargo, si haces zoom hacia el interior del cubo, las caras internas no se renderizarán. Puedes modificar este ejemplo para cargar modelos más complejos.

[Siguiente capítulo](../chapter-10/chapter-10.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-09) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-09)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
