# Capítulo 20 - Dibujado indirecto (modelos estáticos)

Hasta este capítulo, hemos renderizado los modelos enlazando sus uniforms de material, sus texturas, sus búferes de vértices e índices y enviando un comando de dibujado por cada una de las mallas que los componen. En este capítulo, comenzaremos a implementar una forma más eficiente de renderizar: la implementación de un renderizado sin enlaces (*bind-less*, o al menos casi sin enlaces). En este tipo de renderizado no invocamos un montón de comandos de dibujado para dibujar la escena; en su lugar, rellenamos un búfer con las instrucciones que permitirán a la GPU renderizarlos. Esto se denomina renderizado indirecto y es una forma más eficiente de dibujar porque:

* Eliminamos la necesidad de realizar múltiples operaciones de enlace (*bind*) antes de dibujar cada malla.
* Solo necesitamos invocar una única llamada de dibujado (*draw call*).
* Podemos realizar operaciones dentro de la GPU, como el descarte por frustum (*frustum culling*), reduciendo la carga en el lado de la CPU.

Como puedes ver, el objetivo final es maximizar la utilización de la GPU al tiempo que eliminamos posibles cuellos de botella en el lado de la CPU y latencias debidas a las comunicaciones entre la CPU y la GPU. En este capítulo transformaremos nuestro renderizador para usar dibujado indirecto, comenzando únicamente con modelos estáticos. Los modelos animados se tratarán en el próximo capítulo.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-20).

## Conceptos

Antes de explicar el código, expliquemos los conceptos detrás del dibujado indirecto. En esencia, necesitamos crear un búfer que almacene los parámetros de dibujado que se usarán para renderizar los vértices. Puedes pensar en esto como bloques de instrucciones, o comandos de dibujado, que serán leídos por la GPU para indicarle que realice el dibujado. Una vez rellenado el búfer, invocamos `glMultiDrawElementsIndirect` para desencadenar ese proceso. Cada comando de dibujado almacenado en el búfer se define mediante los siguientes parámetros (si estás usando C, esto se modela mediante la estructura `DrawElementsIndirectCommand`):

* `count`: El número de vértices a dibujar (entendiendo un vértice como la estructura que agrupa la posición, la información de la normal, las coordenadas de textura, etc.). Debe contener los mismos valores que el número de vértices que usábamos al invocar `glDrawElements` al renderizar mallas.
* `instanceCount`: El número de instancias a dibujar. Podemos tener varias entidades que comparten el mismo modelo. En lugar de almacenar una instrucción de dibujado para cada entidad, podemos simplemente enviar una única instrucción de dibujado estableciendo el número de entidades que queremos dibujar. Esto se denomina renderizado por instancias (*instanced rendering*) y ahorrará mucho tiempo de cómputo. Sin dibujado indirecto puedes lograr los mismos resultados configurando atributos específicos por VAO. Creo que es incluso más sencillo con esta técnica.
* `firstIndex`: Un desplazamiento (*offset*) en el búfer que contendrá los valores de los índices usados para esta instrucción de dibujado (el desplazamiento se mide en número de índices, no en bytes).
* `baseVertex`: Un desplazamiento en el búfer que contendrá los datos de los vértices (el desplazamiento se mide en número de vértices, no en bytes).
* `baseInstance`: Podemos usar este parámetro para establecer un valor que será compartido por todas las instancias a dibujar. Combinando este valor con el número de la instancia a dibujar podremos acceder a datos por instancia (veremos esto más adelante).

Aunque ya se ha comentado al describir los parámetros, el dibujado indirecto necesita un búfer que contenga los datos de los vértices y otro para los índices. La diferencia es que necesitaremos combinar todos esos datos de las múltiples mallas que conforman los modelos de nuestra escena en un único búfer. Accederemos a los datos específicos de cada malla jugando con los valores de desplazamiento de los parámetros de dibujado.

Otro aspecto que tenemos que resolver es el paso de información de material o datos por entidad (como las matrices de modelo). En capítulos anteriores usábamos uniforms para eso, estableciendo el valor adecuado cuando cambiábamos la malla o las entidades a dibujar. Con el dibujado indirecto no podemos hacer eso; no podemos modificar datos durante el proceso de renderizado, ya que enviamos un conjunto masivo de instrucciones de dibujado de una sola vez. La solución para ello es usar búferes adicionales: podemos almacenar datos por entidad en un búfer y usar el parámetro `baseInstance` (combinado con el identificador de instancia) para acceder a los datos adecuados (por entidad) dentro de ese búfer (veremos más adelante que, en lugar de un búfer, usaremos un arreglo de uniforms, aunque también podrías usar un búfer más simple para ello). Dentro de ese búfer guardaremos índices para acceder a dos búferes adicionales:

* Uno que contendrá los datos de las matrices de modelo.
* Uno que contendrá los datos de material (color albedo, etc.).

Para las texturas usaremos un arreglo de texturas (*array of textures*), que no debe confundirse con una textura de arreglo (*array texture*). Una textura de arreglo es una textura que contiene un arreglo de valores con información de textura, con múltiples imágenes del mismo tamaño. Un arreglo de texturas es una lista de *samplers* que mapean a texturas regulares, por lo que pueden tener diferentes tamaños. Los arreglos de texturas tienen una limitación: su longitud no puede ser arbitraria, tienen un límite que en los ejemplos fijaremos en hasta 16 texturas (aunque quizá quieras comprobar las capacidades de tu GPU antes de establecer ese límite). Dieciséis no es un número alto si estás usando múltiples modelos; para sortear esta limitación tienes dos opciones:

* Usar un atlas de texturas (un archivo de textura gigante que combina texturas individuales). Incluso si no estás usando dibujado indirecto, deberías intentar usar atlas de texturas tanto como sea posible, ya que limita las llamadas de enlace.
* Usar texturas *bindless*. Este enfoque básicamente nos permite pasar manejadores (*handles*, valores enteros de 64 bits) para identificar una textura y usar ese identificador para obtener un *sampler* dentro del programa de shaders. Este debería ser sin duda el camino a seguir con el renderizado indirecto si puedes (no es una característica del núcleo, sino una extensión a partir de la versión 4.4). No usaremos este enfoque porque RenderDoc actualmente no lo soporta (perder la capacidad de depurar sin RenderDoc es un impedimento decisivo para mí).

La siguiente imagen ilustra los búferes y estructuras involucrados en el dibujado indirecto (ten en cuenta que esto solo es válido al renderizar modelos estáticos. Veremos las nuevas estructuras que necesitamos usar al renderizar modelos animados en el próximo capítulo).

![Dibujado indirecto](assets/indirect-drawing.svg)

Ten en cuenta que usaremos arreglos de uniforms para los datos por entidad, los materiales y las matrices de modelo (al fin y al cabo, un arreglo es un búfer, pero podremos acceder a los datos de forma cómoda usando uniforms).

## Implementación

Para poder utilizar el renderizado indirecto (*indirect drawing*), necesitaremos usar al menos la versión 4.6 de OpenGL. Por lo tanto, el primer paso es actualizar las versiones mayor y menor que usamos como *window hints* para la creación de la ventana:

```kotlin
class Window(title: String, opts: WindowOptions, resizeFunc: Callable<Void>) {
    ...
    init {
        ...
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 4)
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 6)
        ...
    }
    ...
}
```

El siguiente paso es modificar el código para cargar todas las mallas en un único búfer, pero, antes de eso, modificaremos la jerarquía de clases que almacena modelos, materiales y mallas. Hasta ahora, los modelos tienen un conjunto de materiales asociados que a su vez contienen un conjunto de mallas. Esta jerarquía de clases se estableció para optimizar las llamadas de dibujado, donde primero iterábamos sobre los modelos, luego sobre los materiales y finalmente sobre las mallas. Cambiaremos esta estructura y dejaremos de almacenar mallas bajo los materiales. En su lugar, las mallas se almacenarán directamente bajo los modelos. Almacenaremos los materiales en una especie de caché y tendremos una referencia a una clave en dicha caché para las mallas. Además de eso, anteriormente creábamos una instancia de `Mesh` para cada una de las mallas del modelo, que en esencia contenía un VAO y los VBO asociados para los datos de la malla. Dado que utilizaremos un único búfer para todas las mallas, solo necesitaremos un único VAO, y sus VBO asociados, para todo el conjunto de mallas de la escena. Por lo tanto, en lugar de almacenar una lista de instancias de `Mesh` bajo la clase `Model`, almacenaremos los datos que se utilizarán para construir los parámetros de dibujado, como el desplazamiento en el búfer de vértices, el desplazamiento para el búfer de índices, etc. Examinemos los cambios uno por uno.

Comenzaremos con la clase `MaterialCache`, que se define así:

```kotlin
package org.lwjglb.engine.graph

class MaterialCache {

    val materialsList: MutableList<Material> = ArrayList()

    init {
        val defaultMaterial = Material()
        materialsList.add(defaultMaterial)
    }

    fun addMaterial(material: Material) {
        materialsList.add(material)
        material.materialIdx = materialsList.size - 1
    }

    fun getMaterial(idx: Int): Material = materialsList[idx]

    companion object {
        const val DEFAULT_MATERIAL_IDX = 0
    }
}
```

Como puedes ver, simplemente almacenamos las instancias de `Material` en una lista. Por lo tanto, para identificar un `Material`, solo necesitamos el índice de esa instancia en la lista. (Este enfoque puede hacer más difícil añadir dinámicamente nuevos materiales, pero es lo suficientemente sencillo para el propósito de este ejemplo. Es posible que quieras cambiar eso y proporcionar un soporte robusto para añadir nuevos modelos, materiales, etc. en tu código). Tendremos que modificar la clase `Material` para eliminar la lista de instancias de `Mesh` y almacenar el índice del material en la caché de materiales:

```kotlin
class Material {
    ...
    var ambientColor: Vector4f = DEFAULT_COLOR
    var diffuseColor: Vector4f = DEFAULT_COLOR
    var materialIdx: Int = 0
    var normalMapPath: String? = null
    var reflectance: Float = 0f
    var specularColor: Vector4f = DEFAULT_COLOR
    var texturePath: String? = null
    ...
}
```

Como se explicó anteriormente, debemos cambiar la clase `Model` para eliminar las referencias a los materiales. En su lugar, mantendremos dos referencias principales:

* Una lista de instancias de `MeshData` (una nueva clase), que contendrá los datos de las mallas leídos mediante Assimp.
* Una lista de instancias de `RenderBuffers.MeshDrawData` (también una nueva clase), que contendrá la información necesaria para el renderizado indirecto (principalmente información de desplazamientos asociada a los búferes de datos explicados anteriormente).

Primero poblaremos la lista de instancias de `MeshData` al cargar los modelos con Assimp, y después construiremos los búferes globales que contendrán los datos, poblando las instancias de `RenderBuffers.MeshDrawData`. Después de eso, podemos eliminar las referencias a las instancias de `MeshData`. Esta no es una solución muy elegante, pero es lo suficientemente simple para explicar los conceptos sin introducir más complejidad usando jerarquías previas y posteriores a la carga. Los cambios en la clase `Model` son los siguientes:

```kotlin
class Model(
    val id: String,
    val meshDataList: List<MeshData>,
    private val animationList: List<Animation>?
) {
    ...
    val entitiesList: MutableList<Entity> = ArrayList()
    val meshDrawDataList: MutableList<RenderBuffers.MeshDrawData> = ArrayList()
    ...
    fun isAnimated(): Boolean = !animationList.isNullOrEmpty()
    ...
}
```

La definición de la clase `MeshData` es muy sencilla. Simplemente almacena posiciones de vértices, coordenadas de textura, etc.:

```kotlin
package org.lwjglb.engine.graph

import org.joml.Vector3f

class MeshData(
    val positions: FloatArray,
    val normals: FloatArray,
    val tangents: FloatArray,
    val bitangents: FloatArray,
    val textCoords: FloatArray,
    val indices: IntArray,
    val boneIndices: IntArray,
    val weights: FloatArray,
    val aabbMin: Vector3f,
    val aabbMax: Vector3f
) {
    var materialIdx: Int = 0
}
```

Los cambios en la clase `ModelLoader` también son bastante sencillos: necesitamos usar la caché de materiales y almacenar los datos leídos en la nueva clase `MeshData` (en lugar de la clase `Mesh` anterior). Además, los materiales no tendrán referencias a los datos de malla, sino que los datos de malla tendrán una referencia al índice del material en la caché:

```kotlin
class ModelLoader {
    ...
    companion object {
        fun loadModel(
            modelId: String,
            modelPath: String,
            textureCache: TextureCache,
            materialCache: MaterialCache,
            animation: Boolean
        ): Model {
            return loadModel(
                modelId,
                modelPath,
                textureCache,
                materialCache,
                aiProcess_GenSmoothNormals or aiProcess_JoinIdenticalVertices or
                    aiProcess_Triangulate or aiProcess_FixInfacingNormals or aiProcess_CalcTangentSpace or
                    aiProcess_LimitBoneWeights or aiProcess_GenBoundingBoxes or
                    if (animation) 0 else aiProcess_PreTransformVertices
            )
        }

        fun loadModel(
            modelId: String,
            modelPath: String,
            textureCache: TextureCache,
            materialCache: MaterialCache,
            flags: Int
        ): Model {
            ...

            for (i in 0 until numMaterials) {
                val aiMaterial = AIMaterial.create(aiScene.mMaterials()!!.get(i))
                val material = processMaterial(aiMaterial, modelDir, textureCache)
                materialCache.addMaterial(material)
                materialList.add(material)
            }

            val numMeshes = aiScene.mNumMeshes()
            val aiMeshes = aiScene.mMeshes()!!
            val meshDataList = ArrayList<MeshData>()
            val boneList = ArrayList<Bone>()
            for (i in 0 until numMeshes) {
                val aiMesh = AIMesh.create(aiMeshes.get(i))
                val meshData = processMesh(aiMesh, boneList)
                val materialIdx = aiMesh.mMaterialIndex()
                if (materialIdx in 0 until materialList.size) {
                    meshData.materialIdx = materialList[materialIdx].materialIdx
                } else {
                    meshData.materialIdx = MaterialCache.DEFAULT_MATERIAL_IDX
                }
                meshDataList.add(meshData)
            }
            ...
            return Model(modelId, meshDataList, animations)
        }
        ...
        private fun processMesh(aiMesh: AIMesh, boneList: List<Bone>): MeshData {
            ...
            return MeshData(
                vertices, normals, tangents, bitangents, textCoords, indices,
                animMeshData.boneIds, animMeshData.weights, aabbMin, aabbMax
            )
        }
    }
}
```

La clase `Scene` será la encargada de mantener la caché de materiales (además, el método `cleanup` ya no es necesario, porque los VAO y VBO dejarán de estar vinculados al mapa de modelos):

```kotlin
class Scene(width: Int, height: Int) {
    ...
    val materialCache: MaterialCache
    ...
    init {
        ...
        materialCache = MaterialCache()
        ...
    }
    ...
}
```

Los cambios en la clase `Mesh` se deben a que introdujimos la clase `MeshData` (es solo cuestión de cambiar los argumentos del constructor y los métodos):

```kotlin
class Mesh(meshData: MeshData) {
    ...
    init {
        aabbMin = meshData.aabbMin
        aabbMax = meshData.aabbMax
        numVertices = meshData.indices.size
        ...
        val positionsBuffer = MemoryUtil.memCallocFloat(meshData.positions.size)
        positionsBuffer.put(0, meshData.positions)
        ...
        val normalsBuffer = MemoryUtil.memCallocFloat(meshData.normals.size)
        normalsBuffer.put(0, meshData.normals)
        ...
        val tangentsBuffer = MemoryUtil.memCallocFloat(meshData.tangents.size)
        tangentsBuffer.put(0, meshData.tangents)
        ...
        val bitangentsBuffer = MemoryUtil.memCallocFloat(meshData.bitangents.size)
        bitangentsBuffer.put(0, meshData.bitangents)
        ...
        val textCoordsBuffer = MemoryUtil.memCallocFloat(meshData.textCoords.size)
        textCoordsBuffer.put(0, meshData.textCoords)
        ...
        val weightsBuffer = MemoryUtil.memCallocFloat(meshData.weights.size)
        weightsBuffer.put(meshData.weights).flip()
        ...
        val boneIndicesBuffer = MemoryUtil.memCallocInt(meshData.boneIndices.size)
        boneIndicesBuffer.put(meshData.boneIndices).flip()
        ...
        val indicesBuffer = MemoryUtil.memCallocInt(meshData.indices.size)
        indicesBuffer.put(0, meshData.indices)
    }
    ...
}
```

Hemos llegado a la creación de una de las nuevas clases clave que crearemos para el renderizado indirecto: la clase `RenderBuffers`. Esta clase creará un único VAO que contendrá los VBO con los datos de todas las mallas. En este caso, solo daremos soporte a modelos estáticos, por lo que necesitaremos un único VAO. La clase `RenderBuffers` comienza así:

```kotlin
class RenderBuffers {

    var staticVaoId: Int = 0
        private set
    private val vboIdList: MutableList<Int> = ArrayList()

    fun cleanup() {
        vboIdList.forEach { glDeleteBuffers(it) }
        glDeleteVertexArrays(staticVaoId)
    }
    ...
}
```

Esta clase define dos métodos para cargar modelos:

* `loadAnimatedModels` para modelos animados. Este no se implementará en este capítulo.
* `loadStaticModels` para modelos sin animaciones.

Esos métodos se definen así:

```kotlin
class RenderBuffers {
    ...
    fun loadAnimatedModels(scene: Scene) {
        // Por completar
    }

    fun loadStaticModels(scene: Scene) {
        val modelList = scene.modelMap.values.filter { !it.isAnimated() }
        staticVaoId = glGenVertexArrays()
        glBindVertexArray(staticVaoId)
        var positionsSize = 0
        var normalsSize = 0
        var textureCoordsSize = 0
        var indicesSize = 0
        var offset = 0
        for (model in modelList) {
            val meshDrawDataList = model.meshDrawDataList
            for (meshData in model.meshDataList) {
                positionsSize += meshData.positions.size
                normalsSize += meshData.normals.size
                textureCoordsSize += meshData.textCoords.size
                indicesSize += meshData.indices.size

                val meshSizeInBytes = meshData.positions.size * 14 * 4
                meshDrawDataList.add(
                    MeshDrawData(
                        meshSizeInBytes, meshData.materialIdx, offset,
                        meshData.indices.size
                    )
                )
                offset = positionsSize / 3
            }
        }

        var vboId = glGenBuffers()
        vboIdList.add(vboId)
        val meshesBuffer = MemoryUtil.memAllocFloat(positionsSize + normalsSize * 3 + textureCoordsSize)
        for (model in modelList) {
            for (meshData in model.meshDataList) {
                populateMeshBuffer(meshesBuffer, meshData)
            }
        }
        meshesBuffer.flip()
        glBindBuffer(GL_ARRAY_BUFFER, vboId)
        glBufferData(GL_ARRAY_BUFFER, meshesBuffer, GL_STATIC_DRAW)
        MemoryUtil.memFree(meshesBuffer)

        defineVertexAttribs()

        // VBO de índices
        vboId = glGenBuffers()
        vboIdList.add(vboId)
        val indicesBuffer = MemoryUtil.memAllocInt(indicesSize)
        for (model in modelList) {
            for (meshData in model.meshDataList) {
                indicesBuffer.put(meshData.indices)
            }
        }
        indicesBuffer.flip()
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, vboId)
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indicesBuffer, GL_STATIC_DRAW)
        MemoryUtil.memFree(indicesBuffer)

        glBindBuffer(GL_ARRAY_BUFFER, 0)
        glBindVertexArray(0)
    }
    ...
}
```

Comenzamos creando un VAO (que se utilizará para los modelos estáticos) y luego iteramos sobre las mallas de los modelos. Utilizaremos un único búfer para almacenar todos los datos, así que simplemente iteramos sobre esos elementos para obtener el tamaño final del búfer. Calcularemos la cantidad de elementos de posición, normales, etc. Aprovechamos ese primer bucle para poblar también la información de desplazamiento que almacenaremos en una lista que contendrá instancias de `RenderBuffers.MeshDrawData`. Después de eso, crearemos un único VBO. Notarás una diferencia importante respecto al de la clase `Mesh` que realizaba una tarea similar al crear el VAO y los VBO. En este caso, usamos un único VBO para posiciones, normales, etc. Simplemente cargamos todos esos datos fila por fila en lugar de utilizar VBO separados. Esto se realiza en `populateMeshBuffer` (que veremos a continuación). Después de eso, creamos el VBO de índices, que contendrá los índices de todas las mallas de todos los modelos.

La clase `MeshDrawData` se define así:

```kotlin
class RenderBuffers {
    ...
    data class MeshDrawData(val sizeInBytes: Int, val materialIdx: Int, val offset: Int, val vertices: Int)
}
```

Básicamente almacena el tamaño de la malla en bytes (`sizeInBytes`), el índice del material al que está asociada, el desplazamiento en el búfer que contiene la información de los vértices y `vertices`, la cantidad de índices de esta malla. El desplazamiento se mide en «filas» (*rows*). Puedes imaginar la porción de la malla que contiene posiciones, normales y coordenadas de textura como una única «fila». Esta «fila» contiene toda la información asociada a un único vértice y será procesada en el *vertex shader*. Por esta razón simplemente dividimos entre tres el número de elementos de posición: cada «fila» tendrá tres elementos de posición, y el número de «filas» en los datos de posiciones coincidirá con el número de «filas» en los datos de normales, y así sucesivamente.

El método `populateMeshBuffer` se define así:

```kotlin
class RenderBuffers {
    ...
    private fun populateMeshBuffer(meshesBuffer: FloatBuffer, meshData: MeshData) {
        val positions = meshData.positions
        val normals = meshData.normals
        val tangents = meshData.tangents
        val bitangents = meshData.bitangents
        val textCoords = meshData.textCoords

        val rows = positions.size / 3
        for (row in 0 until rows) {
            val startPos = row * 3
            val startTextCoord = row * 2
            meshesBuffer.put(positions[startPos])
            meshesBuffer.put(positions[startPos + 1])
            meshesBuffer.put(positions[startPos + 2])
            meshesBuffer.put(normals[startPos])
            meshesBuffer.put(normals[startPos + 1])
            meshesBuffer.put(normals[startPos + 2])
            meshesBuffer.put(tangents[startPos])
            meshesBuffer.put(tangents[startPos + 1])
            meshesBuffer.put(tangents[startPos + 2])
            meshesBuffer.put(bitangents[startPos])
            meshesBuffer.put(bitangents[startPos + 1])
            meshesBuffer.put(bitangents[startPos + 2])
            meshesBuffer.put(textCoords[startTextCoord])
            meshesBuffer.put(textCoords[startTextCoord + 1])
        }
    }
    ...
}
```

Como puedes ver, simplemente iteramos sobre las «filas» de datos y empaquetamos posiciones, normales y coordenadas de textura en el búfer. El método `defineVertexAttribs` se define así:

```kotlin
class RenderBuffers {
    ...
    private fun defineVertexAttribs() {
        val stride = 3 * 4 * 4 + 2 * 4
        var pointer = 0L
        // Posiciones
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, pointer)
        pointer += 3 * 4
        // Normales
        glEnableVertexAttribArray(1)
        glVertexAttribPointer(1, 3, GL_FLOAT, false, stride, pointer)
        pointer += 3 * 4
        // Tangentes
        glEnableVertexAttribArray(2)
        glVertexAttribPointer(2, 3, GL_FLOAT, false, stride, pointer)
        pointer += 3 * 4
        // Bitangentes
        glEnableVertexAttribArray(3)
        glVertexAttribPointer(3, 3, GL_FLOAT, false, stride, pointer)
        pointer += 3 * 4
        // Coordenadas de textura
        glEnableVertexAttribArray(4)
        glVertexAttribPointer(4, 2, GL_FLOAT, false, stride, pointer)
    }
    ...
}
```

Simplemente definimos los atributos de vértice para el VAO igual que en ejemplos anteriores. La única diferencia aquí es que estamos usando un único VBO para ellos.

Antes de examinar los cambios en la clase `SceneRender`, comencemos con el *vertex shader* (`scene.vert`), que empieza así:

```glsl
#version 460

const int MAX_DRAW_ELEMENTS = 100;
const int MAX_ENTITIES = 50;

layout (location=0) in vec3 position;
layout (location=1) in vec3 normal;
layout (location=2) in vec3 tangent;
layout (location=3) in vec3 bitangent;
layout (location=4) in vec2 texCoord;

out vec3 outNormal;
out vec3 outTangent;
out vec3 outBitangent;
out vec2 outTextCoord;
out vec4 outViewPosition;
out vec4 outWorldPosition;
flat out uint outMaterialIdx;

struct DrawElement
{
    int modelMatrixIdx;
    int materialIdx;
};

uniform mat4 projectionMatrix;
uniform mat4 viewMatrix;
uniform mat4 modelMatrix;
uniform DrawElement drawElements[MAX_DRAW_ELEMENTS];
uniform mat4 modelMatrices[MAX_ENTITIES];
...
```

Lo primero que notarás es que hemos incrementado la versión a `460`. También hemos eliminado las constantes asociadas con las animaciones (`MAX_WEIGHTS` y `MAX_BONES`), los atributos para los índices de huesos y el uniform para las matrices de huesos. Verás en el próximo capítulo que ya no necesitaremos esta información aquí para las animaciones. Hemos creado dos nuevas constantes para definir el tamaño de los uniforms `drawElements` y `modelMatrices`. El uniform `drawElements` contendrá instancias de `DrawElement`. Tendrá un elemento por cada malla y entidad asociada. Si recuerdas, grabaremos una única instrucción para dibujar todos los elementos asociados a una malla, estableciendo el número de instancias a dibujar. Sin embargo, necesitaremos datos específicos por entidad, como la matriz de modelo. Esto se almacenará en el arreglo `drawElements`, que también apuntará al índice del material que se utilizará. El arreglo `modelMatrices` simplemente almacenará las matrices de modelo para cada una de las entidades. La información del material se utilizará en el fragment shader, por lo que la pasamos usando la variable de salida `outMaterialIdx`.

La función `main`, dado que no tenemos que lidiar con animaciones, se ha simplificado mucho:

```glsl
...
void main()
{
    vec4 initPos = vec4(position, 1.0);
    vec4 initNormal = vec4(normal, 0.0);
    vec4 initTangent = vec4(tangent, 0.0);
    vec4 initBitangent = vec4(bitangent, 0.0);

    uint idx = gl_BaseInstance + gl_InstanceID;
    DrawElement drawElement = drawElements[idx];
    outMaterialIdx = drawElement.materialIdx;
    mat4 modelMatrix =  modelMatrices[drawElement.modelMatrixIdx];
    mat4 modelViewMatrix = viewMatrix * modelMatrix;
    outWorldPosition = modelMatrix * initPos;
    outViewPosition  = viewMatrix * outWorldPosition;
    gl_Position   = projectionMatrix * outViewPosition;
    outNormal     = normalize(modelViewMatrix * initNormal).xyz;
    outTangent    = normalize(modelViewMatrix * initTangent).xyz;
    outBitangent  = normalize(modelViewMatrix * initBitangent).xyz;
    outTextCoord  = texCoord;
}
```

La clave aquí es obtener el índice adecuado para acceder al arreglo `drawElements`. Usamos las variables integradas `gl_BaseInstance` y `gl_InstanceID`. Al grabar las instrucciones para el dibujado indirecto utilizaremos el atributo `baseInstance`. El valor para ese atributo será el asociado a la variable integrada `gl_BaseInstance`. La variable `gl_InstanceID` comenzará en `0` cada vez que cambiemos de una malla a otra, y se incrementará para cada una de las instancias de las entidades asociadas a los modelos. Por lo tanto, al combinar estas dos variables podremos acceder a la información específica por entidad en el arreglo `drawElements`. Una vez que tenemos el índice adecuado, simplemente transformamos las posiciones y la información de normales como en versiones anteriores del shader.

El fragment shader de la escena (`scene.frag`) se define así:

```glsl
#version 400

const int MAX_MATERIALS  = 20;
const int MAX_TEXTURES = 16;

in vec3 outNormal;
in vec3 outTangent;
in vec3 outBitangent;
in vec2 outTextCoord;
in vec4 outViewPosition;
in vec4 outWorldPosition;
flat in uint outMaterialIdx;

layout (location = 0) out vec4 buffAlbedo;
layout (location = 1) out vec4 buffNormal;
layout (location = 2) out vec4 buffSpecular;

struct Material
{
    vec4 diffuse;
    vec4 specular;
    float reflectance;
    int normalMapIdx;
    int textureIdx;
};

uniform sampler2D txtSampler[MAX_TEXTURES];
uniform Material materials[MAX_MATERIALS];

vec3 calcNormal(int idx, vec3 normal, vec3 tangent, vec3 bitangent, vec2 textCoords) {
    mat3 TBN = mat3(tangent, bitangent, normal);
    vec3 newNormal = texture(txtSampler[idx], textCoords).rgb;
    newNormal = normalize(newNormal * 2.0 - 1.0);
    newNormal = normalize(TBN * newNormal);
    return newNormal;
}

void main() {
    Material material = materials[outMaterialIdx];
    vec4 text_color = texture(txtSampler[material.textureIdx], outTextCoord);
    vec4 diffuse = text_color + material.diffuse;
    if (diffuse.a < 0.5) {
        discard;
    }
    vec4 specular = text_color + material.specular;

    vec3 normal = outNormal;
    if (material.normalMapIdx > 0) {
        normal = calcNormal(material.normalMapIdx, outNormal, outTangent, outBitangent, outTextCoord);
    }

    buffAlbedo   = vec4(diffuse.xyz, material.reflectance);
    buffNormal   = vec4(0.5 * normal + 0.5, 1.0);
    buffSpecular = specular;
}
```

Los cambios principales están relacionados con la forma en que accedemos a la información de los materiales y las texturas. Ahora tendremos un arreglo con la información de los materiales, al cual se accederá mediante el índice que calculamos en el vertex shader y que ahora se encuentra en la variable de entrada `outMaterialIdx` (la cual tiene el modificador `flat`, que indica que este valor no debe interpolarse desde la etapa de vértices hacia la de fragmentos). Usaremos un arreglo de texturas para acceder tanto a texturas normales como a mapas de normales. Los índices a esas texturas se almacenan ahora en la estructura `Material`. Dado que accederemos al arreglo de samplers usando expresiones no constantes, necesitamos actualizar la versión de GLSL a 400 (esa característica solo está disponible desde OpenGL 4.0).

Ahora es momento de examinar los cambios en la clase `SceneRender`. Comenzaremos definiendo un conjunto de constantes que se usarán en el código, un identificador para el buffer que contendrá las instrucciones de dibujado indirecto (`staticRenderBufferHandle`) y el número de comandos de dibujado (`staticDrawCount`). También necesitaremos modificar el método `createUniforms` de acuerdo con los cambios en los shaders mostrados anteriormente:

```kotlin
class SceneRender {
    ...
    companion object {
        const val MAX_DRAW_ELEMENTS = 100
        const val MAX_ENTITIES = 50
        private const val COMMAND_SIZE = 5 * 4
        private const val MAX_MATERIALS = 20
        private const val MAX_TEXTURES = 16
    }
    ...
    private val entitiesIdxMap: MutableMap<String, Int>
    ...
    private var staticDrawCount = 0
    private var staticRenderBufferHandle = 0
    ...
    init {
        ...
        entitiesIdxMap = HashMap()
    }

    private fun createUniforms() {
        uniformsMap = UniformsMap(shaderProgram.programId)
        uniformsMap.createUniform("projectionMatrix")
        uniformsMap.createUniform("viewMatrix")

        for (i in 0 until MAX_TEXTURES) {
            uniformsMap.createUniform("txtSampler[$i]")
        }

        for (i in 0 until MAX_MATERIALS) {
            val name = "materials[$i]"
            uniformsMap.createUniform("$name.diffuse")
            uniformsMap.createUniform("$name.specular")
            uniformsMap.createUniform("$name.reflectance")
            uniformsMap.createUniform("$name.normalMapIdx")
            uniformsMap.createUniform("$name.textureIdx")
        }

        for (i in 0 until MAX_DRAW_ELEMENTS) {
            val name = "drawElements[$i]"
            uniformsMap.createUniform("$name.modelMatrixIdx")
            uniformsMap.createUniform("$name.materialIdx")
        }

        for (i in 0 until MAX_ENTITIES) {
            uniformsMap.createUniform("modelMatrices[$i]")
        }
    }
    ...
}
```

El mapa `entitiesIdxMap` almacenará la posición en la lista de entidades asociadas a un modelo en la que se encuentra cada entidad. Almacenamos esa información en un `Map` usando el identificador de la entidad como clave. Necesitaremos esta información más adelante, ya que los comandos de dibujado indirecto se grabarán iterando sobre las mallas asociadas a cada modelo. Los cambios principales están en el método `render`, que se define así:

```kotlin
class SceneRender {
    ...
    fun render(scene: Scene, renderBuffers: RenderBuffers, gBuffer: GBuffer) {
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, gBuffer.gBufferId)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        glViewport(0, 0, gBuffer.width, gBuffer.height)
        glDisable(GL_BLEND)

        shaderProgram.bind()

        uniformsMap.setUniform("projectionMatrix", scene.projection.projMatrix)
        uniformsMap.setUniform("viewMatrix", scene.camera.viewMatrix)

        val textureCache = scene.textureCache
        val textures = textureCache.getAll().toList()
        val numTextures = textures.size
        if (numTextures > MAX_TEXTURES) {
            Logger.warn("Solo se pueden usar $MAX_TEXTURES texturas")
        }
        for (i in 0 until min(MAX_TEXTURES, numTextures)) {
            uniformsMap.setUniform("txtSampler[$i]", i)
            val texture = textures[i]
            glActiveTexture(GL_TEXTURE0 + i)
            texture.bind()
        }

        var entityIdx = 0
        for (model in scene.modelMap.values) {
            val entities = model.entitiesList
            for (entity in entities) {
                uniformsMap.setUniform("modelMatrices[$entityIdx]", entity.modelMatrix)
                entityIdx++
            }
        }

        // Mallas estáticas
        var drawElement = 0
        for (model in scene.modelMap.values) {
            if (model.isAnimated) {
                continue
            }
            val entities = model.entitiesList
            for (meshDrawData in model.meshDrawDataList) {
                for (entity in entities) {
                    val name = "drawElements[$drawElement]"
                    uniformsMap.setUniform("$name.modelMatrixIdx", entitiesIdxMap[entity.id]!!)
                    uniformsMap.setUniform("$name.materialIdx", meshDrawData.materialIdx)
                    drawElement++
                }
            }
        }
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, staticRenderBufferHandle)
        glBindVertexArray(renderBuffers.staticVaoId)
        glMultiDrawElementsIndirect(GL_TRIANGLES, GL_UNSIGNED_INT, 0, staticDrawCount, 0)
        glBindVertexArray(0)

        glEnable(GL_BLEND)
        shaderProgram.unbind()
    }
    ...
}
```

Puedes ver que ahora tenemos que enlazar el arreglo de samplers de textura y activar todas las unidades de textura. Además de eso, iteramos sobre las entidades y configuramos los valores de los uniforms para las matrices de modelo. El siguiente paso es configurar el uniform del arreglo `drawElements` con los valores adecuados para cada una de las entidades que apuntarán al índice de la matriz de modelo y al índice del material. Después de eso, llamamos a la función `glMultiDrawElementsIndirect` para realizar el dibujado indirecto. Previamente, necesitamos enlazar los buffers que contienen las instrucciones de dibujado (comandos de dibujado) y el VAO que contiene los datos de las mallas y los índices. Pero, ¿cuándo rellenamos el buffer para el dibujado indirecto? La respuesta es que esto no necesita realizarse en cada llamada de renderizado; si no hay cambios en el número de entidades, puedes grabar ese buffer una vez y usarlo en cada llamada de renderizado. En este ejemplo específico, simplemente rellenaremos ese buffer al inicio. Esto significa que, si deseas hacer cambios en el número de entidades, necesitarías volver a crear ese buffer (deberías hacer eso en tu propio motor).

El método que realmente construye el buffer de dibujado indirecto se llama `setupStaticCommandBuffer` y se define así:

```kotlin
class SceneRender {
    ...
    private fun setupStaticCommandBuffer(scene: Scene) {
        val modelList = scene.modelMap.values.filter { !it.isAnimated }
        var numMeshes = 0
        for (model in modelList) {
            numMeshes += model.meshDrawDataList.size
        }

        var firstIndex = 0
        var baseInstance = 0
        val commandBuffer = MemoryUtil.memAlloc(numMeshes * COMMAND_SIZE)
        for (model in modelList) {
            val entities = model.entitiesList
            val numEntities = entities.size
            for (meshDrawData in model.meshDrawDataList) {
                // count (cantidad de vértices)
                commandBuffer.putInt(meshDrawData.vertices)
                // instanceCount (cantidad de instancias)
                commandBuffer.putInt(numEntities)
                commandBuffer.putInt(firstIndex)
                // baseVertex (vértice base)
                commandBuffer.putInt(meshDrawData.offset)
                commandBuffer.putInt(baseInstance)

                firstIndex += meshDrawData.vertices
                baseInstance += entities.size
            }
        }
        commandBuffer.flip()

        staticDrawCount = commandBuffer.remaining() / COMMAND_SIZE

        staticRenderBufferHandle = glGenBuffers()
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, staticRenderBufferHandle)
        glBufferData(GL_DRAW_INDIRECT_BUFFER, commandBuffer, GL_DYNAMIC_DRAW)

        MemoryUtil.memFree(commandBuffer)
    }
    ...
}
```

Primero calculamos el número total de mallas. Después de eso, crearemos el buffer que contendrá las instrucciones de dibujado indirecto y lo rellenaremos. Como puedes ver, primero reservamos un `ByteBuffer`. Este buffer contendrá tantos conjuntos de instrucciones como mallas haya. Cada conjunto de instrucciones de dibujado está compuesto por cinco atributos, cada uno de ellos con una longitud de 4 bytes (la longitud total de cada conjunto de parámetros es lo que define la constante `COMMAND_SIZE`). Una vez que tenemos el buffer, comenzamos a iterar sobre las mallas asociadas al modelo. Revisa el inicio de este capítulo para encontrar la estructura que requiere el dibujado indirecto. Además de eso, también rellenamos el uniform `drawElements` usando el `Map` que calculamos previamente, para obtener correctamente el índice de la matriz de modelo para cada entidad. Finalmente, simplemente creamos un buffer de GPU y volcamos los datos en él.

Necesitaremos actualizar el método `cleanup` para liberar el buffer de dibujado indirecto:

```kotlin
class SceneRender {
    ...
    fun cleanup() {
        shaderProgram.cleanup()
        glDeleteBuffers(staticRenderBufferHandle)
    }
    ...
}
```

Necesitaremos un nuevo método para configurar los valores del uniform de materiales:

```kotlin
class SceneRender {
    ...
    private fun setupMaterialsUniform(textureCache: TextureCache, materialCache: MaterialCache) {
        val textures = textureCache.getAll().toList()
        val numTextures = textures.size
        if (numTextures > MAX_TEXTURES) {
            Logger.warn("Solo se pueden usar $MAX_TEXTURES texturas")
        }
        val texturePosMap = HashMap<String, Int>()
        for (i in 0 until min(MAX_TEXTURES, numTextures)) {
            texturePosMap[textures[i].texturePath] = i
        }

        shaderProgram.bind()
        val materialList = materialCache.materialsList
        val numMaterials = materialList.size
        for (i in 0 until numMaterials) {
            val material = materialCache.getMaterial(i)
            val name = "materials[$i]"
            uniformsMap.setUniform("$name.diffuse", material.diffuseColor)
            uniformsMap.setUniform("$name.specular", material.specularColor)
            uniformsMap.setUniform("$name.reflectance", material.reflectance)
            val normalMapPath = material.normalMapPath
            var idx = 0
            if (normalMapPath != null) {
                idx = texturePosMap.getOrPut(normalMapPath) { 0 }
            }
            uniformsMap.setUniform("$name.normalMapIdx", idx)
            val texture = textureCache.getTexture(material.texturePath)
            idx = texturePosMap.getOrPut(texture.texturePath) { 0 }
            uniformsMap.setUniform("$name.textureIdx", idx)
        }
        shaderProgram.unbind()
    }
    ...
}
```

Simplemente verificamos que no estemos superando el número máximo de texturas soportadas (`MAX_TEXTURES`) y creamos un arreglo con la información de los materiales que usamos en los capítulos anteriores. El único cambio es que necesitaremos almacenar el índice de la textura asociada y de los mapas de normales en la información del material.

Necesitamos otro método para actualizar el mapa de índices de entidades:

```kotlin
class SceneRender {
    ...
    private fun setupEntitiesData(scene: Scene) {
        entitiesIdxMap.clear()
        var entityIdx = 0
        for (model in scene.modelMap.values) {
            val entities = model.entitiesList
            for (entity in entities) {
                entitiesIdxMap[entity.id] = entityIdx
                entityIdx++
            }
        }
    }
    ...
}
```

Para completar los cambios en la clase `SceneRender`, crearemos un método que envuelve los métodos `setupXX` para que pueda invocarse desde la clase `Render`:

```kotlin
class SceneRender {
    ...
    fun setupData(scene: Scene) {
        setupEntitiesData(scene)
        setupStaticCommandBuffer(scene)
        setupMaterialsUniform(scene.textureCache, scene.materialCache)
    }
    ...
}
```

También cambiaremos el proceso de renderizado de sombras para usar dibujado indirecto. Los cambios en el vertex shader (`shadow.vert`) son bastante similares: no usaremos información de animación y necesitaremos acceder a las matrices de modelo adecuadas usando la combinación de las variables integradas `gl_BaseInstance` y `gl_InstanceID`. En este caso, no necesitamos información de materiales, por lo que el fragment shader (`shadow.frag`) no cambia.

```glsl
#version 460

const int MAX_DRAW_ELEMENTS = 100;
const int MAX_ENTITIES = 50;

layout (location=0) in vec3 position;
layout (location=1) in vec3 normal;
layout (location=2) in vec3 tangent;
layout (location=3) in vec3 bitangent;
layout (location=4) in vec2 texCoord;

struct DrawElement
{
    int modelMatrixIdx;
};

uniform mat4 modelMatrix;
uniform mat4 projViewMatrix;
uniform DrawElement drawElements[MAX_DRAW_ELEMENTS];
uniform mat4 modelMatrices[MAX_ENTITIES];

void main()
{
    vec4 initPos = vec4(position, 1.0);
    uint idx = gl_BaseInstance + gl_InstanceID;
    int modelMatrixIdx = drawElements[idx].modelMatrixIdx;
    mat4 modelMatrix = modelMatrices[modelMatrixIdx];
    gl_Position = projViewMatrix * modelMatrix * initPos;
}
```

Los cambios en `ShadowRender` también son bastante similares a los de la clase `SceneRender`:

```kotlin
class ShadowRender {

    companion object {
        private const val COMMAND_SIZE = 5 * 4
    }
    ...
    private val entitiesIdxMap: MutableMap<String, Int>
    ...
    private var staticRenderBufferHandle = 0
    ...
    init {
        ...
        entitiesIdxMap = HashMap()
    }

    fun cleanup() {
        shaderProgram.cleanup()
        shadowBuffer.cleanup()
        glDeleteBuffers(staticRenderBufferHandle)
    }

    private fun createUniforms() {
        ...
        for (i in 0 until SceneRender.MAX_DRAW_ELEMENTS) {
            val name = "drawElements[$i]"
            uniformsMap.createUniform("$name.modelMatrixIdx")
        }

        for (i in 0 until SceneRender.MAX_ENTITIES) {
            uniformsMap.createUniform("modelMatrices[$i]")
        }
    }
    ...
}
```

El método `createUniforms` debe actualizarse para usar los nuevos uniforms y `cleanup` debe liberar el buffer de dibujado indirecto. El método `render` ahora usará `glMultiDrawElementsIndirect` en lugar de enviar comandos de dibujado individuales para mallas y entidades:

```kotlin
class ShadowRender {
    ...
    fun render(scene: Scene, renderBuffers: RenderBuffers) {
        CascadeShadow.updateCascadeShadows(cascadeShadows, scene)

        glBindFramebuffer(GL_FRAMEBUFFER, shadowBuffer.depthMapFBO)
        glViewport(0, 0, ShadowBuffer.SHADOW_MAP_WIDTH, ShadowBuffer.SHADOW_MAP_HEIGHT)

        shaderProgram.bind()

        var entityIdx = 0
        for (model in scene.modelMap.values) {
            val entities = model.entitiesList
            for (entity in entities) {
                uniformsMap.setUniform("modelMatrices[$entityIdx]", entity.modelMatrix)
                entityIdx++
            }
        }

        for (i in 0 until CascadeShadow.SHADOW_MAP_CASCADE_COUNT) {
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, shadowBuffer.depthMapTexture.ids[i], 0)
            glClear(GL_DEPTH_BUFFER_BIT)
        }

        // Mallas estáticas
        var drawElement = 0
        for (model in scene.modelMap.values) {
            if (model.isAnimated) {
                continue
            }
            val entities = model.entitiesList
            for (meshDrawData in model.meshDrawDataList) {
                for (entity in entities) {
                    val name = "drawElements[$drawElement]"
                    uniformsMap.setUniform("$name.modelMatrixIdx", entitiesIdxMap[entity.id]!!)
                    drawElement++
                }
            }
        }
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, staticRenderBufferHandle)
        glBindVertexArray(renderBuffers.staticVaoId)
        for (i in 0 until CascadeShadow.SHADOW_MAP_CASCADE_COUNT) {
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, shadowBuffer.depthMapTexture.ids[i], 0)

            val shadowCascade = cascadeShadows[i]
            uniformsMap.setUniform("projViewMatrix", shadowCascade.projViewMatrix)

            glMultiDrawElementsIndirect(GL_TRIANGLES, GL_UNSIGNED_INT, 0, staticDrawCount, 0)
        }
        glBindVertexArray(0)

        shaderProgram.unbind()
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
    }
    ...
}
```

Finalmente, necesitamos un método similar para configurar el buffer de dibujado indirecto y el mapa de entidades:

```kotlin
class ShadowRender {
    ...
    fun setupData(scene: Scene) {
        setupEntitiesData(scene)
        setupStaticCommandBuffer(scene)
    }

    private fun setupEntitiesData(scene: Scene) {
        entitiesIdxMap.clear()
        var entityIdx = 0
        for (model in scene.modelMap.values) {
            val entities = model.entitiesList
            for (entity in entities) {
                entitiesIdxMap[entity.id] = entityIdx
                entityIdx++
            }
        }
    }

    private fun setupStaticCommandBuffer(scene: Scene) {
        val modelList = scene.modelMap.values.filter { !it.isAnimated }
        val entitiesIdxMap = HashMap<String, Int>()
        var entityIdx = 0
        var numMeshes = 0
        for (model in scene.modelMap.values) {
            val entities = model.entitiesList
            numMeshes += model.meshDrawDataList.size
            for (entity in entities) {
                entitiesIdxMap[entity.id] = entityIdx
                entityIdx++
            }
        }

        var firstIndex = 0
        var baseInstance = 0
        var drawElement = 0
        shaderProgram.bind()
        val commandBuffer = MemoryUtil.memAlloc(numMeshes * COMMAND_SIZE)
        for (model in modelList) {
            val entities = model.entitiesList
            val numEntities = entities.size
            for (meshDrawData in model.meshDrawDataList) {
                // count (cantidad de vértices)
                commandBuffer.putInt(meshDrawData.vertices)
                // instanceCount (cantidad de instancias)
                commandBuffer.putInt(numEntities)
                commandBuffer.putInt(firstIndex)
                // baseVertex (vértice base)
                commandBuffer.putInt(meshDrawData.offset)
                commandBuffer.putInt(baseInstance)

                firstIndex += meshDrawData.vertices
                baseInstance += entities.size

                for (entity in entities) {
                    val name = "drawElements[$drawElement]"
                    uniformsMap.setUniform("$name.modelMatrixIdx", entitiesIdxMap[entity.id]!!)
                    drawElement++
                }
            }
        }
        commandBuffer.flip()
        shaderProgram.unbind()

        staticDrawCount = commandBuffer.remaining() / COMMAND_SIZE

        staticRenderBufferHandle = glGenBuffers()
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, staticRenderBufferHandle)
        glBufferData(GL_DRAW_INDIRECT_BUFFER, commandBuffer, GL_DYNAMIC_DRAW)

        MemoryUtil.memFree(commandBuffer)
    }
}
```

En la clase `Render`, solo necesitamos instanciar la clase `RenderBuffers` y proporcionar un nuevo método `setupData` que pueda llamarse cuando se hayan creado todos los modelos y entidades para crear los búferes de dibujo indirecto y los datos asociados.

```kotlin
class Render(window: Window) {
    ...
    private val renderBuffers: RenderBuffers

    init {
        ...
        renderBuffers = RenderBuffers()
    }

    fun cleanup() {
        ...
        renderBuffers.cleanup()
    }
    ...
    fun render(window: Window, scene: Scene) {
        shadowRender.render(scene, renderBuffers)
        sceneRender.render(scene, renderBuffers, gBuffer)
        ...
    }
    ...
    fun setupData(scene: Scene) {
        renderBuffers.loadStaticModels(scene)
        renderBuffers.loadAnimatedModels(scene)
        sceneRender.setupData(scene)
        shadowRender.setupData(scene)
        val modelList = ArrayList(scene.modelMap.values)
        modelList.forEach { it.meshDataList.clear() }
    }
}
```

Necesitamos actualizar la clase `TextureCache` para proporcionar un método que devuelva todas las texturas:

```kotlin
class TextureCache {
    ...
    fun getAll(): Collection<Texture> {
        return textureMap.values
    }
    ...
}
```

Dado que hemos modificado la jerarquía de clases que maneja los modelos y materiales, necesitamos actualizar la clase `SkyBox` (cargar modelos individuales ahora requiere pasos adicionales):

```kotlin
class SkyBox(skyBoxModelPath: String, textureCache: TextureCache, materialCache: MaterialCache) {

    val material: Material
    val mesh: Mesh
    ...
    init {
        skyBoxModel = ModelLoader.loadModel("skybox-model", skyBoxModelPath, textureCache, materialCache, false)
        val meshData = skyBoxModel.meshDataList[0]
        material = materialCache.getMaterial(meshData.materialIdx)
        mesh = Mesh(meshData)
        skyBoxModel.meshDataList.clear()
        skyBoxEntity = Entity("skyBoxEntity-entity", skyBoxModel.id)
    }

    fun cleanuo() {
        mesh.cleanup()
    }
    ...
}
```

Estos cambios también afectan a la clase `SkyBoxRender`. Para el renderizado del *skybox* no utilizaremos dibujo indirecto (no vale la pena, ya que solo renderizaremos una malla):

```kotlin
class SkyBoxRender {
    ...
    fun render(scene: Scene) {
        val skyBox = scene.skyBox ?: return
        shaderProgram.bind()

        uniformsMap.setUniform("projectionMatrix", scene.projection.projMatrix)
        viewMatrix.set(scene.camera.viewMatrix)
        viewMatrix.m30(0f)
        viewMatrix.m31(0f)
        viewMatrix.m32(0f)
        uniformsMap.setUniform("viewMatrix", viewMatrix)
        uniformsMap.setUniform("txtSampler", 0)

        val skyBoxEntity = skyBox.skyBoxEntity
        val textureCache = scene.textureCache
        val material = skyBox.material
        val mesh = skyBox.mesh
        val texture = textureCache.getTexture(material.texturePath)
        glActiveTexture(GL_TEXTURE0)
        texture.bind()

        uniformsMap.setUniform("diffuse", material.diffuseColor)
        uniformsMap.setUniform("hasTexture", if (texture.texturePath == TextureCache.DEFAULT_TEXTURE) 0 else 1)

        glBindVertexArray(mesh.vaoId)

        uniformsMap.setUniform("modelMatrix", skyBoxEntity.modelMatrix)
        glDrawElements(GL_TRIANGLES, mesh.numVertices, GL_UNSIGNED_INT, 0)

        glBindVertexArray(0)

        shaderProgram.unbind()
    }
    ...
}
```

En la clase `Scene`, ya no necesitamos invocar el método `cleanup` de `Scene` (ya que los datos asociados a los búferes están en la clase `RenderBuffers`):

```kotlin
class Engine {
    ...
    private fun cleanup() {
        appLogic.cleanup()
        render.cleanup()
        window.cleanup()
    }
    ...
}
```

Por último, en la clase `Main`, cargaremos dos entidades asociadas a un modelo de cubo. Las rotaremos de forma independiente para comprobar que el código funciona correctamente. La parte más importante es llamar al método `setupData` de la clase `Render` cuando todo esté cargado.

```kotlin
class Main : IAppLogic {
    ...
    private lateinit var cubeEntity1: Entity
    private lateinit var cubeEntity2: Entity
    ...
    private var rotation = 0f

    override fun init(window: Window, scene: Scene, render: Render) {
        ...
        val terrainModel = ModelLoader.loadModel(
            terrainModelId, "resources/models/terrain/terrain.obj",
            scene.textureCache, scene.materialCache, false
        )
        ...
        val cubeModel = ModelLoader.loadModel(
            "cube-model", "resources/models/cube/cube.obj",
            scene.textureCache, scene.materialCache, false
        )
        scene.addModel(cubeModel)
        cubeEntity1 = Entity("cube-entity-1", cubeModel.id)
        cubeEntity1.setPosition(0f, 2f, -1f)
        cubeEntity1.updateModelMatrix()
        scene.addEntity(cubeEntity1)

        cubeEntity2 = Entity("cube-entity-2", cubeModel.id)
        cubeEntity2.setPosition(-2f, 2f, -1f)
        cubeEntity2.updateModelMatrix()
        scene.addEntity(cubeEntity2)

        render.setupData(scene)
        ...
        val skyBox = SkyBox(
            "resources/models/skybox/skybox.obj", scene.textureCache,
            scene.materialCache
        )
        ...
    }
    ...
    override fun update(window: Window, scene: Scene, diffTimeMillis: Long) {
        rotation += 1.5f
        if (rotation > 360) {
            rotation = 0f
        }
        cubeEntity1.setRotation(1f, 1f, 1f, Math.toRadians(rotation.toDouble()).toFloat())
        cubeEntity1.updateModelMatrix()

        cubeEntity2.setRotation(1f, 1f, 1f, Math.toRadians((360 - rotation).toDouble()).toFloat())
        cubeEntity2.updateModelMatrix()
    }
}

fun main() {
    ...
    val gameEng = Engine("chapter-20", opts, main)
    ...
}
```

Con todos estos cambios implementados, deberías poder ver algo similar a esto.

![Captura de pantalla](assets/chapter-20_screenshot.png)

[Siguiente capítulo](../chapter-21/chapter-21.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-20) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-20)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
