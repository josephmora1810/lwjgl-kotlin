# Capítulo 21 - Dibujado indirecto (modelos animados) y compute shaders

En este capítulo añadiremos soporte para modelos animados al utilizar dibujado indirecto. Para ello, introduciremos un nuevo tema: los *compute shaders* (shaders de cómputo). Usaremos *compute shaders* para transformar los vértices del modelo desde la pose de enlace (*binding pose*) hasta su posición final (según la animación actual). Una vez hecho esto, podremos usar shaders convencionales para renderizarlos, sin necesidad de distinguir entre modelos animados y no animados durante el renderizado. Además, podremos desacoplar las transformaciones de animación del proceso de renderizado. Al hacerlo, podremos actualizar las animaciones de los modelos a una frecuencia distinta a la frecuencia de renderizado (no necesitaremos transformar los vértices animados en cada fotograma si no han cambiado).

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-20).

## Conceptos

Antes de explicar el código, veamos los conceptos detrás del dibujado indirecto para modelos animados. El enfoque que seguiremos será más o menos el mismo que el utilizado en el capítulo anterior. Tendremos un *buffer* global que contendrá los datos de los vértices. La diferencia principal es que primero utilizaremos un *compute shader* para transformar los vértices desde la pose de enlace hasta la pose final. Además, no utilizaremos múltiples instancias para un mismo modelo. La razón es que, aunque tengamos varias entidades que compartan el mismo modelo animado, pueden encontrarse en estados de animación distintos (la animación puede haber empezado más tarde, tener una tasa de actualización menor o incluso puede que la animación específica seleccionada para el modelo sea diferente). Por lo tanto, necesitaremos, dentro del *buffer* global que contendrá los vértices animados, un bloque único de datos por cada entidad.

Seguiremos necesitando conservar los datos de enlace (*binding data*); para ello crearemos otro *buffer* global que abarcará todas las mallas de la escena. En este caso no necesitamos tener bloques separados por entidad, sino solo uno por malla. El *compute shader* accederá a ese *buffer* de datos de poses de enlace, lo procesará para cada una de las entidades y almacenará los resultados en otro *buffer* global con una estructura similar a la utilizada para los modelos estáticos.

## Carga de modelos

Necesitamos actualizar la clase `Model`, ya que dejaremos de almacenar los datos de las matrices de huesos en esta clase. En su lugar, esa información se guardará en un *buffer* común. Por lo tanto, la clase interna `AnimatedFrame` ya no puede ser un `record` (los `record` son inmutables; en Kotlin usaremos una clase regular con propiedades mutables `var`).

```kotlin
class Model {
    ...
    class AnimatedFrame(var bonesMatrices: Array<Matrix4f>?) {
        var offset: Int = 0

        fun clearData() {
            bonesMatrices = null
        }
    }
    ...
}
```

El hecho de pasar de un `record` a una clase interna regular, cambiando la forma en que accedemos a los atributos de la clase `Model`, requiere una ligera modificación en la clase `ModelLoader`:

```kotlin
class ModelLoader {
    ...
    companion object {
        ...
        private fun buildFrameMatrices(
            aiAnimation: AIAnimation,
            boneList: List<Bone>,
            animatedFrame: Model.AnimatedFrame,
            frame: Int,
            node: Node,
            parentTransformation: Matrix4f,
            globalInverseTransform: Matrix4f
        ) {
            ...
            for (bone in affectedBones) {
                ...
                animatedFrame.bonesMatrices!![bone.boneId] = boneTransform
            }
            ...
        }
        ...
    }
}
```

Revisemos ahora los nuevos *buffers* globales que necesitaremos, los cuales se gestionarán en la clase `RenderBuffers`:

```kotlin
class RenderBuffers {

    var animVaoId: Int = 0
        private set
    var bindingPosesBuffer: Int = 0
        private set
    var bonesIndicesWeightsBuffer: Int = 0
        private set
    var bonesMatricesBuffer: Int = 0
        private set
    var destAnimationBuffer: Int = 0
        private set
    ...
    fun cleanup() {
        ...
        glDeleteVertexArrays(animVaoId)
    }
    ...
}
```

El atributo `animVaoId` almacenará el VAO que definirá los datos que contendrán los vértices de animación transformados, es decir, los datos después de haber sido procesados por el *compute shader* (recuerda, un bloque por malla y entidad). Los datos en sí se almacenarán en un *buffer*, cuyo identificador se guardará en `destAnimationBuffer`. Necesitamos acceder a ese *buffer* en el *compute shader*, el cual no entiende de VAOs, solo de *buffers*. También necesitaremos almacenar las matrices de huesos, y los índices y pesos en dos *buffers* representados por `bonesMatricesBuffer` y `bonesIndicesWeightsBuffer` respectivamente. En el método `cleanup` no debemos olvidar liberar el nuevo VAO. También debemos añadir *getters* (en Kotlin, propiedades con `private set`) para los nuevos atributos.

Ahora podemos implementar el método `loadAnimatedModels`, que comienza así:

```kotlin
class RenderBuffers {
    ...
    fun loadAnimatedModels(scene: Scene) {
        val modelList = scene.modelMap.values.filter { it.isAnimated }
        loadBindingPoses(modelList)
        loadBonesMatricesBuffer(modelList)
        loadBonesIndicesWeights(modelList)

        animVaoId = glGenVertexArrays()
        glBindVertexArray(animVaoId)
        var positionsSize = 0
        var normalsSize = 0
        var textureCoordsSize = 0
        var indicesSize = 0
        var offset = 0
        var chunkBindingPoseOffset = 0
        var bindingPoseOffset = 0
        var chunkWeightsOffset = 0
        var weightsOffset = 0
        for (model in modelList) {
            val entities = model.entitiesList
            for (entity in entities) {
                val meshDrawDataList = model.meshDrawDataList
                bindingPoseOffset = chunkBindingPoseOffset
                weightsOffset = chunkWeightsOffset
                for (meshData in model.meshDataList) {
                    positionsSize += meshData.positions.size
                    normalsSize += meshData.normals.size
                    textureCoordsSize += meshData.textCoords.size
                    indicesSize += meshData.indices.size

                    val meshSizeInBytes = (meshData.positions.size + meshData.normals.size * 3 + meshData.textCoords.size) * 4
                    meshDrawDataList.add(
                        MeshDrawData(
                            meshSizeInBytes, meshData.materialIdx, offset,
                            meshData.indices.size, AnimMeshDrawData(entity, bindingPoseOffset, weightsOffset)
                        )
                    )
                    bindingPoseOffset += meshSizeInBytes / 4
                    val groupSize = ceil(meshSizeInBytes.toFloat() / (14 * 4)).toInt()
                    weightsOffset += groupSize * 2 * 4
                    offset = positionsSize / 3
                }
            }
            chunkBindingPoseOffset += bindingPoseOffset
            chunkWeightsOffset += weightsOffset
        }

        destAnimationBuffer = glGenBuffers()
        vboIdList.add(destAnimationBuffer)
        val meshesBuffer = MemoryUtil.memAllocFloat(positionsSize + normalsSize * 3 + textureCoordsSize)
        for (model in modelList) {
            model.entitiesList.forEach { _ ->
                for (meshData in model.meshDataList) {
                    populateMeshBuffer(meshesBuffer, meshData)
                }
            }
        }
        meshesBuffer.flip()
        glBindBuffer(GL_ARRAY_BUFFER, destAnimationBuffer)
        glBufferData(GL_ARRAY_BUFFER, meshesBuffer, GL_STATIC_DRAW)
        MemoryUtil.memFree(meshesBuffer)

        defineVertexAttribs()

        // VBO de índices
        val vboId = glGenBuffers()
        vboIdList.add(vboId)
        val indicesBuffer = MemoryUtil.memAllocInt(indicesSize)
        for (model in modelList) {
            model.entitiesList.forEach { _ ->
                for (meshData in model.meshDataList) {
                    indicesBuffer.put(meshData.indices)
                }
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

Más adelante veremos cómo se definen los siguientes métodos, pero por ahora:

* `loadBindingPoses`: almacena la información de la pose de enlace (*binding pose*) de todas las mallas asociadas a los modelos animados.
* `loadBonesMatricesBuffer`: almacena las matrices de huesos para cada animación de los modelos animados.
* `loadBonesIndicesWeights`: almacena la información de los índices de huesos y pesos de los modelos animados.

El código es muy similar a `loadStaticModels`: empezamos creando un VAO para modelos animados y luego iteramos sobre las mallas de los modelos. Utilizaremos un único *buffer* para contener todos los datos, por lo que simplemente iteramos sobre esos elementos para obtener el tamaño final del *buffer*. Ten en cuenta que el primer bucle es un poco diferente al de la versión estática. Necesitamos iterar sobre las entidades asociadas a un modelo y, para cada una de ellas, calcular el tamaño de todas las mallas asociadas.

Examinemos el método `loadBindingPoses`:

```kotlin
class RenderBuffers {
    ...
    private fun loadBindingPoses(modelList: List<Model>) {
        var meshSize = 0
        for (model in modelList) {
            for (meshData in model.meshDataList) {
                meshSize += meshData.positions.size + meshData.normals.size * 3 +
                    meshData.textCoords.size + meshData.indices.size
            }
        }

        bindingPosesBuffer = glGenBuffers()
        vboIdList.add(bindingPosesBuffer)
        val meshesBuffer = MemoryUtil.memAllocFloat(meshSize)
        for (model in modelList) {
            for (meshData in model.meshDataList) {
                populateMeshBuffer(meshesBuffer, meshData)
            }
        }
        meshesBuffer.flip()
        glBindBuffer(GL_SHADER_STORAGE_BUFFER, bindingPosesBuffer)
        glBufferData(GL_SHADER_STORAGE_BUFFER, meshesBuffer, GL_STATIC_DRAW)
        MemoryUtil.memFree(meshesBuffer)

        glBindBuffer(GL_ARRAY_BUFFER, 0)
    }
    ...
}
```

El método `loadBindingPoses` itera sobre todos los modelos animados para obtener el tamaño total necesario para alojar todas las mallas asociadas. Con ese tamaño, se crea un *buffer* y se rellena usando `populateMeshBuffer`, que ya estaba presente en el capítulo anterior. Por lo tanto, almacenamos los vértices de la pose de enlace de todas las mallas de los modelos animados en un único *buffer*. Accederemos a este *buffer* en el *compute shader*, por lo que puedes ver que utilizamos el indicador `GL_SHADER_STORAGE_BUFFER` al enlazarlo.

El método `loadBonesMatricesBuffer` se define así:

```kotlin
class RenderBuffers {
    ...
    private fun loadBonesMatricesBuffer(modelList: List<Model>) {
        var bufferSize = 0
        for (model in modelList) {
            val animationsList = model.animationList
            for (animation in animationsList) {
                val frameList = animation.frames
                for (frame in frameList) {
                    val matrices = frame.bonesMatrices!!
                    bufferSize += matrices.size * 64
                }
            }
        }

        bonesMatricesBuffer = glGenBuffers()
        vboIdList.add(bonesMatricesBuffer)
        val dataBuffer = MemoryUtil.memAlloc(bufferSize)
        val matrixSize = 4 * 4 * 4
        for (model in modelList) {
            val animationsList = model.animationList
            for (animation in animationsList) {
                val frameList = animation.frames
                for (frame in frameList) {
                    frame.offset = dataBuffer.position() / matrixSize
                    val matrices = frame.bonesMatrices!!
                    for (matrix in matrices) {
                        matrix.get(dataBuffer)
                        dataBuffer.position(dataBuffer.position() + matrixSize)
                    }
                    frame.clearData()
                }
            }
        }
        dataBuffer.flip()

        glBindBuffer(GL_SHADER_STORAGE_BUFFER, bonesMatricesBuffer)
        glBufferData(GL_SHADER_STORAGE_BUFFER, dataBuffer, GL_STATIC_DRAW)
        MemoryUtil.memFree(dataBuffer)
    }
    ...
}
```

Empezamos iterando sobre los datos de animación de cada uno de los modelos, obteniendo las matrices de transformación asociadas (para todos los huesos) de cada uno de los fotogramas animados con el fin de calcular el tamaño del *buffer* que contendrá toda esa información. Una vez tenemos el tamaño, creamos el *buffer* y comenzamos a rellenarlo (en el segundo bucle) con dichas matrices. Al igual que con el *buffer* anterior, accederemos a este *buffer* en el *compute shader*, por lo que debemos usar el indicador `GL_SHADER_STORAGE_BUFFER`.

El método `loadBonesIndicesWeights` se define así:

```kotlin
class RenderBuffers {
    ...
    private fun loadBonesIndicesWeights(modelList: List<Model>) {
        var bufferSize = 0
        for (model in modelList) {
            for (meshData in model.meshDataList) {
                bufferSize += meshData.boneIndices.size * 4 + meshData.weights.size * 4
            }
        }
        val dataBuffer = MemoryUtil.memAlloc(bufferSize)
        for (model in modelList) {
            for (meshData in model.meshDataList) {
                val bonesIndices = meshData.boneIndices
                val weights = meshData.weights
                val rows = bonesIndices.size / 4
                for (row in 0 until rows) {
                    val startPos = row * 4
                    dataBuffer.putFloat(weights[startPos])
                    dataBuffer.putFloat(weights[startPos + 1])
                    dataBuffer.putFloat(weights[startPos + 2])
                    dataBuffer.putFloat(weights[startPos + 3])
                    dataBuffer.putFloat(bonesIndices[startPos].toFloat())
                    dataBuffer.putFloat(bonesIndices[startPos + 1].toFloat())
                    dataBuffer.putFloat(bonesIndices[startPos + 2].toFloat())
                    dataBuffer.putFloat(bonesIndices[startPos + 3].toFloat())
                }
            }
        }
        dataBuffer.flip()

        bonesIndicesWeightsBuffer = glGenBuffers()
        vboIdList.add(bonesIndicesWeightsBuffer)
        glBindBuffer(GL_SHADER_STORAGE_BUFFER, bonesIndicesWeightsBuffer)
        glBufferData(GL_SHADER_STORAGE_BUFFER, dataBuffer, GL_STATIC_DRAW)
        MemoryUtil.memFree(dataBuffer)

        glBindBuffer(GL_SHADER_STORAGE_BUFFER, 0)
    }
    ...
}
```

Al igual que en los métodos anteriores, almacenaremos la información de los pesos y los índices de los huesos en un único *buffer*, por lo que primero debemos calcular su tamaño y posteriormente rellenarlo. Como en los *buffers* anteriores, accederemos a este *buffer* en el *compute shader*, por lo que necesitamos usar el indicador `GL_SHADER_STORAGE_BUFFER`.

## Shaders de cómputo

Es turno ahora de implementar las transformaciones de animación mediante *compute shaders* (shaders de cómputo). Como se ha dicho antes, un *compute shader* es como cualquier otro shader, salvo que no impone restricciones sobre sus entradas ni sobre sus salidas. Los utilizaremos para transformar datos: tendrán acceso a los *buffers* globales que contienen la información sobre las poses de enlace (*binding poses*) y las matrices de transformación de la animación, y volcarán el resultado en otro *buffer*. El código del shader para animaciones (`anim.comp`) se define así:

```glsl
#version 460

layout (std430, binding=0) readonly buffer srcBuf {
    float data[];
} srcVector;

layout (std430, binding=1) readonly buffer weightsBuf {
    float data[];
} weightsVector;

layout (std430, binding=2) readonly buffer bonesBuf {
    mat4 data[];
} bonesMatrices;

layout (std430, binding=3) buffer dstBuf {
    float data[];
} dstVector;

struct DrawParameters
{
    int srcOffset;
    int srcSize;
    int weightsOffset;
    int bonesMatricesOffset;
    int dstOffset;
};
uniform DrawParameters drawParameters;

layout (local_size_x=1, local_size_y=1, local_size_z=1) in;

void main()
{
    int baseIdx = int(gl_GlobalInvocationID.x) * 14;
    uint baseIdxWeightsBuf  = drawParameters.weightsOffset + int(gl_GlobalInvocationID.x) * 8;
    uint baseIdxSrcBuf = drawParameters.srcOffset + baseIdx;
    uint baseIdxDstBuf = drawParameters.dstOffset + baseIdx;
    if (baseIdx >= drawParameters.srcSize) {
        return;
    }

    vec4 weights = vec4(weightsVector.data[baseIdxWeightsBuf], weightsVector.data[baseIdxWeightsBuf + 1], weightsVector.data[baseIdxWeightsBuf + 2], weightsVector.data[baseIdxWeightsBuf + 3]);
    ivec4 bonesIndices = ivec4(weightsVector.data[baseIdxWeightsBuf + 4], weightsVector.data[baseIdxWeightsBuf + 5], weightsVector.data[baseIdxWeightsBuf + 6], weightsVector.data[baseIdxWeightsBuf + 7]);

    vec4 position = vec4(srcVector.data[baseIdxSrcBuf], srcVector.data[baseIdxSrcBuf + 1], srcVector.data[baseIdxSrcBuf + 2], 1);
    position =
    weights.x * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.x] * position +
    weights.y * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.y] * position +
    weights.z * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.z] * position +
    weights.w * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.w] * position;
    dstVector.data[baseIdxDstBuf] = position.x / position.w;
    dstVector.data[baseIdxDstBuf + 1] = position.y / position.w;
    dstVector.data[baseIdxDstBuf + 2] = position.z / position.w;

    baseIdxSrcBuf += 3;
    baseIdxDstBuf += 3;
    vec4 normal = vec4(srcVector.data[baseIdxSrcBuf], srcVector.data[baseIdxSrcBuf + 1], srcVector.data[baseIdxSrcBuf + 2], 0);
    normal =
    weights.x * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.x] * normal +
    weights.y * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.y] * normal +
    weights.z * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.z] * normal +
    weights.w * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.w] * normal;
    dstVector.data[baseIdxDstBuf] = normal.x;
    dstVector.data[baseIdxDstBuf + 1] = normal.y;
    dstVector.data[baseIdxDstBuf + 2] = normal.z;

    baseIdxSrcBuf += 3;
    baseIdxDstBuf += 3;
    vec4 tangent = vec4(srcVector.data[baseIdxSrcBuf], srcVector.data[baseIdxSrcBuf + 1], srcVector.data[baseIdxSrcBuf + 2], 0);
    tangent =
    weights.x * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.x] * tangent +
    weights.y * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.y] * tangent +
    weights.z * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.z] * tangent +
    weights.w * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.w] * tangent;
    dstVector.data[baseIdxDstBuf] = tangent.x;
    dstVector.data[baseIdxDstBuf + 1] = tangent.y;
    dstVector.data[baseIdxDstBuf + 2] = tangent.z;

    baseIdxSrcBuf += 3;
    baseIdxDstBuf += 3;
    vec4 bitangent = vec4(srcVector.data[baseIdxSrcBuf], srcVector.data[baseIdxSrcBuf + 1], srcVector.data[baseIdxSrcBuf + 2], 0);
    bitangent =
    weights.x * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.x] * bitangent +
    weights.y * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.y] * bitangent +
    weights.z * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.z] * bitangent +
    weights.w * bonesMatrices.data[drawParameters.bonesMatricesOffset + bonesIndices.w] * bitangent;
    dstVector.data[baseIdxDstBuf] = bitangent.x;
    dstVector.data[baseIdxDstBuf + 1] = bitangent.y;
    dstVector.data[baseIdxDstBuf + 2] = bitangent.z;

    baseIdxSrcBuf += 3;
    baseIdxDstBuf += 3;
    vec2 textCoords = vec2(srcVector.data[baseIdxSrcBuf], srcVector.data[baseIdxSrcBuf + 1]);
    dstVector.data[baseIdxDstBuf] = textCoords.x;
    dstVector.data[baseIdxDstBuf + 1] = textCoords.y;
}
```

Como puedes ver, el código es muy similar al utilizado en capítulos anteriores para la animación (desenrollando los bucles). Notarás que necesitamos aplicar un desplazamiento (*offset*) para cada malla, ya que los datos ahora se almacenan en un *buffer* común, para poder soportar constantes (*push constants* / parámetros por llamada) en el *compute shader*. Los datos de entrada y salida se definen como un conjunto de *buffers*:

* `srcVector`: este *buffer* contendrá la información de los vértices (posiciones, normales, etc.).
* `weightsVector`: este *buffer* contendrá los pesos del estado de animación actual para una malla y entidad específicas.
* `bonesMatrices`: lo mismo, pero con la información de las matrices de huesos.
* `dstVector`: este *buffer* almacenará el resultado de aplicar las transformaciones de animación.

Lo interesante es cómo calculamos ese desplazamiento. La variable `gl_GlobalInvocationID` contendrá el índice del elemento de trabajo que se está ejecutando actualmente en el *compute shader*. En nuestro caso, crearemos tantos elementos de trabajo como "bloques" (*chunks*) tengamos en el *buffer* global. Cada bloque modela los datos de un vértice: posición, normales, coordenadas de textura, etc. Por lo tanto, para los datos de vértices, cada vez que se incrementa el índice del elemento de trabajo, debemos avanzar en el *buffer* 14 posiciones (14 flotantes: 3 para posiciones, 3 para normales, 3 para bitangentes, 3 para tangentes y 2 para coordenadas de textura). Lo mismo se aplica al *buffer* de pesos, que almacena los datos de los pesos (4 flotantes) y los índices de huesos (4 flotantes) asociados a cada vértice. También utilizamos el desplazamiento de vértice para movernos a lo largo del *buffer* de poses de enlace y del *buffer* de destino, junto con los datos de `drawParameters`, que apuntan al desplazamiento base para cada malla y entidad.

Usaremos este shader en una nueva clase llamada `AnimationRender`, que se define así:

```kotlin
package org.lwjglb.engine.graph

import org.lwjgl.opengl.GL43.*
import org.lwjglb.engine.scene.*
import kotlin.math.ceil

class AnimationRender {

    private val shaderProgram: ShaderProgram
    private lateinit var uniformsMap: UniformsMap

    init {
        val shaderModuleDataList = listOf(
            ShaderProgram.ShaderModuleData("resources/shaders/anim.comp", GL_COMPUTE_SHADER)
        )
        shaderProgram = ShaderProgram(shaderModuleDataList)
        createUniforms()
    }

    fun cleanup() {
        shaderProgram.cleanup()
    }

    private fun createUniforms() {
        uniformsMap = UniformsMap(shaderProgram.programId)
        uniformsMap.createUniform("drawParameters.srcOffset")
        uniformsMap.createUniform("drawParameters.srcSize")
        uniformsMap.createUniform("drawParameters.weightsOffset")
        uniformsMap.createUniform("drawParameters.bonesMatricesOffset")
        uniformsMap.createUniform("drawParameters.dstOffset")
    }

    fun render(scene: Scene, globalBuffer: RenderBuffers) {
        shaderProgram.bind()
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 0, globalBuffer.bindingPosesBuffer)
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 1, globalBuffer.bonesIndicesWeightsBuffer)
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 2, globalBuffer.bonesMatricesBuffer)
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 3, globalBuffer.destAnimationBuffer)

        var dstOffset = 0
        for (model in scene.modelMap.values) {
            if (model.isAnimated) {
                for (meshDrawData in model.meshDrawDataList) {
                    val animMeshDrawData = meshDrawData.animMeshDrawData!!
                    val entity = animMeshDrawData.entity
                    val frame = entity.animationData!!.currentFrame
                    val groupSize = ceil(meshDrawData.sizeInBytes.toFloat() / (14 * 4)).toInt()
                    uniformsMap.setUniform("drawParameters.srcOffset", animMeshDrawData.bindingPoseOffset)
                    uniformsMap.setUniform("drawParameters.srcSize", meshDrawData.sizeInBytes / 4)
                    uniformsMap.setUniform("drawParameters.weightsOffset", animMeshDrawData.weightsOffset)
                    uniformsMap.setUniform("drawParameters.bonesMatricesOffset", frame.offset)
                    uniformsMap.setUniform("drawParameters.dstOffset", dstOffset)
                    glDispatchCompute(groupSize, 1, 1)
                    dstOffset += meshDrawData.sizeInBytes / 4
                }
            }
        }

        glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT)
        shaderProgram.unbind()
    }
}
```

Como puedes ver, la definición es bastante sencilla: al crear el shader debemos indicar `GL_COMPUTE_SHADER` para señalar que se trata de un *compute shader*. Los *uniforms* que usamos contendrán el desplazamiento en el *buffer* de poses de enlace, en el *buffer* de pesos y matrices y en el *buffer* de destino. En el método `render` simplemente iteramos sobre los modelos y obtenemos los datos de dibujado de malla (*mesh draw data*) para cada entidad con el fin de despachar una llamada al *compute shader* invocando `glDispatchCompute`. La clave está en volver a usar la variable `groupSize`. Como puedes ver, debemos invocar el shader tantas veces como bloques de vértices haya en la malla.

## Otros cambios

Necesitamos actualizar la clase `SceneRender` para renderizar las entidades asociadas a los modelos animados. Los cambios se muestran a continuación:

```kotlin
class SceneRender {
    ...
    private var animDrawCount = 0
    private var animRenderBufferHandle = 0
    ...
    fun cleanup() {
        ...
        glDeleteBuffers(animRenderBufferHandle)
    }
    ...
    fun render(scene: Scene, renderBuffers: RenderBuffers, gBuffer: GBuffer) {
        ...
        // Mallas animadas
        drawElement = 0
        for (model in scene.modelMap.values) {
            if (!model.isAnimated) {
                continue
            }
            for (meshDrawData in model.meshDrawDataList) {
                val animMeshDrawData = meshDrawData.animMeshDrawData!!
                val entity = animMeshDrawData.entity
                val name = "drawElements[$drawElement]"
                uniformsMap.setUniform("$name.modelMatrixIdx", entitiesIdxMap[entity.id]!!)
                uniformsMap.setUniform("$name.materialIdx", meshDrawData.materialIdx)
                drawElement++
            }
        }
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, animRenderBufferHandle)
        glBindVertexArray(renderBuffers.animVaoId)
        glMultiDrawElementsIndirect(GL_TRIANGLES, GL_UNSIGNED_INT, 0L, animDrawCount, 0)

        glBindVertexArray(0)
        glEnable(GL_BLEND)
        shaderProgram.unbind()
    }

    private fun setupAnimCommandBuffer(scene: Scene) {
        val modelList = scene.modelMap.values.filter { it.isAnimated }
        var numMeshes = 0
        for (model in modelList) {
            numMeshes += model.meshDrawDataList.size
        }

        var firstIndex = 0
        var baseInstance = 0
        val commandBuffer = MemoryUtil.memAlloc(numMeshes * COMMAND_SIZE)
        for (model in modelList) {
            for (meshDrawData in model.meshDrawDataList) {
                // count (cantidad de vértices)
                commandBuffer.putInt(meshDrawData.vertices)
                // instanceCount (cantidad de instancias)
                commandBuffer.putInt(1)
                commandBuffer.putInt(firstIndex)
                // baseVertex (vértice base)
                commandBuffer.putInt(meshDrawData.offset)
                commandBuffer.putInt(baseInstance)

                firstIndex += meshDrawData.vertices
                baseInstance++
            }
        }
        commandBuffer.flip()

        animDrawCount = commandBuffer.remaining() / COMMAND_SIZE

        animRenderBufferHandle = glGenBuffers()
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, animRenderBufferHandle)
        glBufferData(GL_DRAW_INDIRECT_BUFFER, commandBuffer, GL_DYNAMIC_DRAW)

        MemoryUtil.memFree(commandBuffer)
    }

    fun setupData(scene: Scene) {
        ...
        setupAnimCommandBuffer(scene)
        ...
    }
    ...
}
```

El código para renderizar modelos animados es bastante similar al utilizado para entidades estáticas. La diferencia es que no agrupamos las entidades que comparten el mismo modelo, sino que necesitamos registrar instrucciones de dibujado para cada una de las entidades y sus mallas asociadas.

También debemos actualizar la clase `ShadowRender` para renderizar los modelos animados:

```kotlin
class ShadowRender {
    ...
    private var animDrawCount = 0
    private var animRenderBufferHandle = 0
    ...
    fun cleanup() {
        ...
        glDeleteBuffers(animRenderBufferHandle)
    }
    ...
    fun render(scene: Scene, renderBuffers: RenderBuffers) {
        ...
        // Mallas animadas
        drawElement = 0
        for (model in scene.modelMap.values) {
            if (!model.isAnimated) {
                continue
            }
            for (meshDrawData in model.meshDrawDataList) {
                val animMeshDrawData = meshDrawData.animMeshDrawData!!
                val entity = animMeshDrawData.entity
                val name = "drawElements[$drawElement]"
                uniformsMap.setUniform("$name.modelMatrixIdx", entitiesIdxMap[entity.id]!!)
                drawElement++
            }
        }
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, animRenderBufferHandle)
        glBindVertexArray(renderBuffers.animVaoId)
        for (i in 0 until CascadeShadow.SHADOW_MAP_CASCADE_COUNT) {
            glFramebufferTexture2D(
                GL_FRAMEBUFFER,
                GL_DEPTH_ATTACHMENT,
                GL_TEXTURE_2D,
                shadowBuffer.depthMapTexture.ids[i],
                0
            )

            val shadowCascade = cascadeShadows[i]
            uniformsMap.setUniform("projViewMatrix", shadowCascade.projViewMatrix)

            glMultiDrawElementsIndirect(GL_TRIANGLES, GL_UNSIGNED_INT, 0L, animDrawCount, 0)
        }

        glBindVertexArray(0)
    }

    private fun setupAnimCommandBuffer(scene: Scene) {
        val modelList = scene.modelMap.values.filter { it.isAnimated }
        var numMeshes = 0
        for (model in modelList) {
            numMeshes += model.meshDrawDataList.size
        }

        var firstIndex = 0
        var baseInstance = 0
        val commandBuffer = MemoryUtil.memAlloc(numMeshes * COMMAND_SIZE)
        for (model in modelList) {
            for (meshDrawData in model.meshDrawDataList) {
                val animMeshDrawData = meshDrawData.animMeshDrawData!!
                val entity = animMeshDrawData.entity
                // count (cantidad de vértices)
                commandBuffer.putInt(meshDrawData.vertices)
                // instanceCount (cantidad de instancias)
                commandBuffer.putInt(1)
                commandBuffer.putInt(firstIndex)
                // baseVertex (vértice base)
                commandBuffer.putInt(meshDrawData.offset)
                commandBuffer.putInt(baseInstance)

                firstIndex += meshDrawData.vertices
                baseInstance++
            }
        }
        commandBuffer.flip()

        animDrawCount = commandBuffer.remaining() / COMMAND_SIZE

        animRenderBufferHandle = glGenBuffers()
        glBindBuffer(GL_DRAW_INDIRECT_BUFFER, animRenderBufferHandle)
        glBufferData(GL_DRAW_INDIRECT_BUFFER, commandBuffer, GL_DYNAMIC_DRAW)

        MemoryUtil.memFree(commandBuffer)
    }
}
```

En la clase `Render` solo tenemos que instanciar la clase `AnimationRender` y utilizarla en el bucle `render` y en el método `cleanup`. En el bucle `render` invocaremos el método `render` de la clase `AnimationRender` justo al principio, para que las transformaciones de animación se apliquen antes de renderizar la escena.

```kotlin
class Render(window: Window) {

    private val animationRender: AnimationRender
    ...
    init {
        ...
        animationRender = AnimationRender()
        ...
    }

    fun cleanup() {
        ...
        animationRender.cleanup()
        ...
    }

    fun render(window: Window, scene: Scene) {
        animationRender.render(scene, renderBuffers)
        ...
    }
    ...
}
```

Por último, en la clase `Main` crearemos dos entidades animadas que tendrán una frecuencia de actualización de animación diferente para comprobar que separamos correctamente la información por entidad:

```kotlin
class Main : IAppLogic {
    ...
    private lateinit var animationData1: AnimationData
    private lateinit var animationData2: AnimationData
    ...
    override fun init(window: Window, scene: Scene, render: Render) {
        ...
        val bobModelId = "bobModel"
        val bobModel = ModelLoader.loadModel(
            bobModelId, "resources/models/bob/boblamp.md5mesh",
            scene.textureCache, scene.materialCache, true
        )
        scene.addModel(bobModel)
        val bobEntity = Entity("bobEntity-1", bobModelId)
        bobEntity.scale = 0.05f
        bobEntity.updateModelMatrix()
        animationData1 = AnimationData(bobModel.animationList[0])
        bobEntity.animationData = animationData1
        scene.addEntity(bobEntity)

        val bobEntity2 = Entity("bobEntity-2", bobModelId)
        bobEntity2.setPosition(2f, 0f, 0f)
        bobEntity2.scale = 0.025f
        bobEntity2.updateModelMatrix()
        animationData2 = AnimationData(bobModel.animationList[0])
        bobEntity2.animationData = animationData2
        scene.addEntity(bobEntity2)
        ...
    }
    ...
    override fun update(window: Window, scene: Scene, diffTimeMillis: Long) {
        animationData1.nextFrame()
        if (diffTimeMillis % 2 == 0L) {
            animationData2.nextFrame()
        }
        ...
    }
}

fun main() {
    ...
    val gameEng = Engine("chapter-21", opts, main)
    ...
}
```

Con todos estos cambios implementados deberías poder ver algo similar a esto.

![Captura de pantalla](assets/chapter-21_screenshot.png)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-21) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-21)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
