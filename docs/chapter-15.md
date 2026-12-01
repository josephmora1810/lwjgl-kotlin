# Capítulo 15 - Animaciones

Hasta ahora solo hemos cargado modelos 3D estáticos, pero en este capítulo aprenderemos cómo animarlos. Al pensar en animaciones, el primer enfoque consiste en crear diferentes mallas para cada posición del modelo, cargarlas en la GPU y dibujarlas secuencialmente para crear la ilusión de movimiento. Aunque este enfoque es perfecto para algunos juegos, no es muy eficiente en términos de consumo de memoria. Aquí es donde entra en juego la animación esquelética (*skeletal animation*). Aprenderemos a cargar estos modelos utilizando [assimp](https://github.com/assimp/assimp).

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-15).

## Soporte de anti-aliasing

En este capítulo también añadiremos soporte para *anti-aliasing*. Hasta este momento es posible que hayas visto bordes dentados (efecto sierra) en los modelos. Para eliminar esos efectos, aplicaremos *anti-aliasing*, que básicamente utiliza los valores de varias muestras para construir el valor final de cada píxel. En nuestro caso, usaremos cuatro valores muestreados. Necesitamos configurar esto como una pista de ventana (*window hint*) antes de la creación de la imagen (y añadir una nueva opción de ventana para controlarlo):

```kotlin
class Window(title: String, opts: WindowOptions, resizeFunc: () -> Unit) {
    ...
    init {
        ...
        if (opts.antiAliasing) {
            glfwWindowHint(GLFW_SAMPLES, 4)
        }
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3)
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2)
        ...
    }
    ...
    class WindowOptions {
        var antiAliasing: Boolean = false
        ...
    }
}
```

En la clase `Render` necesitamos habilitar el muestreo múltiple (*multi-sampling*) (además de eso, eliminamos el descarte de caras o *face culling* para renderizar correctamente el modelo de ejemplo):

```kotlin
class Render(window: Window) {
    ...
    init {
        GL.createCapabilities()
        glEnable(GL_MULTISAMPLE)
        glEnable(GL_DEPTH_TEST)

        sceneRender = SceneRender()
        guiRender = GuiRender(window)
        skyBoxRender = SkyBoxRender()
    }
    ...
}
```

## Introducción

En la animación esquelética, la forma en que se anima un modelo está definida por su esqueleto subyacente. Un esqueleto se define mediante una jerarquía de elementos especiales llamados huesos (*bones*). Estos huesos están definidos por su posición y rotación. También hemos dicho que es una jerarquía, lo que significa que la posición final de cada hueso se ve afectada por la posición de sus padres. Por ejemplo, piensa en una muñeca: la posición de la muñeca se modifica si un personaje mueve el codo y también si mueve el hombro.

Los huesos no tienen por qué representar un hueso físico o una articulación: son artefactos que permiten a los artistas modelar una animación. Además de los huesos seguimos teniendo vértices, los puntos que definen los triángulos que componen un modelo 3D. Pero en la animación esquelética, los vértices se dibujan en función de la posición de los huesos con los que están relacionados.

Para este capítulo he consultado muchas fuentes diferentes, pero he encontrado dos que ofrecen una explicación muy buena sobre cómo crear un modelo animado. Estas fuentes se pueden consultar en:

* [http://www.3dgep.com/gpu-skinning-of-md5-models-in-opengl-and-cg/](http://www.3dgep.com/gpu-skinning-of-md5-models-in-opengl-and-cg/)
* [http://ogldev.atspace.co.uk/www/tutorial38/tutorial38.html](http://ogldev.atspace.co.uk/www/tutorial38/tutorial38.html)

Si cargas un modelo que contiene animaciones con el código actual, obtendrás lo que se conoce como la pose de enlace (*binding pose*). Puedes probarlo (con el código del capítulo anterior) y podrás ver el modelo 3D perfectamente. La pose de enlace define las posiciones, normales y coordenadas de textura del modelo sin verse afectadas por ninguna animación en absoluto. Un modelo animado define, en esencia, la siguiente información adicional:

* Una estructura en forma de árbol, compuesta por huesos, que define una jerarquía en la que podemos componer transformaciones.
* Cada malla, además de contener información sobre la posición de los vértices, normales, etc., incluirá información sobre con qué huesos se relaciona cada vértice (usando un índice de hueso) y cuánto se ve afectado (es decir, modulando el efecto mediante un factor de peso).
* Un conjunto de fotogramas clave de animación (*key frames*) que definen las transformaciones específicas que deben aplicarse a cada hueso y, por extensión, modificarán los vértices asociados. Un modelo puede definir varias animaciones y cada una de ellas puede estar compuesta por varios fotogramas clave. Al animar iteramos sobre esos fotogramas clave (que definen una duración) e incluso podemos interpolar entre ellos. En esencia, para un instante específico de tiempo aplicamos a cada vértice las transformaciones asociadas a los huesos relacionados.

Revisemos primero las estructuras manejadas por assimp que contienen información de animación. Empezaremos primero con la información de huesos y pesos. Para cada `AIMesh`, podemos acceder a las posiciones de los vértices, coordenadas de textura e índices. Las mallas también almacenan una lista de huesos. Cada hueso está definido por los siguientes atributos:

* Un nombre.
* Una matriz de desplazamiento (*offset matrix*): se usará más adelante para calcular las transformaciones finales que debe utilizar cada hueso.

Los huesos también apuntan a una lista de pesos (*weights*). Cada peso está definido por los siguientes atributos:

* Un factor de peso, es decir, el número que se usará para modular la influencia de la transformación del hueso asociada a cada vértice.
* Un identificador de vértice, es decir, el vértice asociado al hueso actual.

La siguiente imagen muestra las relaciones entre todos estos elementos.

![Estructuras de animación](assets/mesh_bones_weights_vertices.png)

Por lo tanto, cada vértice, además de contener posición, normales y coordenadas de textura, tendrá ahora un conjunto de índices (normalmente cuatro valores) de los huesos que afectan a esos vértices (`jointIndices`) y un conjunto de pesos que modularán ese efecto. Cada vértice se modificará según las matrices de transformación asociadas a cada articulación para calcular su posición final. Por consiguiente, necesitaremos ampliar el VAO asociado a cada malla para almacenar esa información, tal como se muestra en la siguiente figura.

![VAO de animación](assets/static_vao_animation_vao.png)

El objeto de escena de Assimp define una jerarquía de nodos (*Node*). Cada nodo está definido por un nombre y una lista de nodos hijos. Las animaciones utilizan estos nodos para definir las transformaciones que deben aplicarse. Esta jerarquía definida es, de hecho, la jerarquía de los huesos. Todo hueso es un nodo y tiene un padre, excepto el nodo raíz, y posiblemente un conjunto de hijos. Existen nodos especiales que no son huesos; se utilizan para agrupar transformaciones y deben tenerse en cuenta al calcular las transformaciones. Otro aspecto es que esta jerarquía de nodos está definida para todo el modelo: no tenemos jerarquías separadas para cada malla.

Una escena también define un conjunto de animaciones. Un mismo modelo puede tener más de una animación para modelar cómo un personaje camina, corre, etc. Cada una de estas animaciones define diferentes transformaciones. Una animación tiene los siguientes atributos:

* Un nombre.
* Una duración. Es decir, la duración en el tiempo de la animación. El nombre puede parecer confuso, ya que una animación es la lista de transformaciones que deben aplicarse a cada nodo para cada fotograma diferente.
* Una lista de canales de animación (*animation channels*). Un canal de animación contiene, para un instante específico de tiempo, la información de traslación, rotación y escalado que debe aplicarse a cada nodo. La clase que modela los datos contenidos en los canales de animación es `AINodeAnim`. Los canales de animación podrían asimilarse a los fotogramas clave.

La siguiente figura muestra las relaciones entre todos los elementos descritos anteriormente.

![Animaciones de nodos](assets/node_animations.png)

Para un instante de tiempo específico, para un fotograma, la transformación que se aplica a un hueso es la transformación definida en el canal de animación para ese instante, multiplicada por las transformaciones de todos los nodos padres hasta llegar al nodo raíz. Por ello, necesitamos extraer la información almacenada en la escena; el proceso es el siguiente:

* Construir la jerarquía de nodos.
* Para cada animación, iterar sobre cada canal de animación (para cada nodo de animación) y construir las matrices de transformación para cada uno de los huesos para todos los posibles fotogramas de animación. Esas matrices de transformación son una combinación de la matriz de transformación del nodo asociado al hueso y las matrices de transformación del hueso.
* Comenzamos en el nodo raíz y, para cada fotograma, construimos la matriz de transformación para ese nodo, que es la matriz de transformación del nodo multiplicada por la composición de las matrices de traslación, rotación y escala de ese fotograma específico para ese nodo.
* A continuación obtenemos los huesos asociados a ese nodo y complementamos esa transformación multiplicando las matrices de desplazamiento (*offset matrices*) de los huesos. El resultado será una matriz de transformación asociada a los huesos relacionados para ese fotograma específico, la cual se utilizará en los shaders.
* Después de eso, iteramos sobre los nodos hijos, pasando la matriz de transformación del nodo padre para que también se utilice en combinación con las transformaciones de los nodos hijos.

## Implementación

Comencemos analizando los cambios en la clase `ModelLoader`:

```kotlin
object ModelLoader {

    const val MAX_BONES = 150
    private val IDENTITY_MATRIX = Matrix4f()
    ...
    fun loadModel(modelId: String, modelPath: String, textureCache: TextureCache, animation: Boolean): Model {
        return loadModel(
            modelId,
            modelPath,
            textureCache,
            aiProcess_GenSmoothNormals or aiProcess_JoinIdenticalVertices or
                aiProcess_Triangulate or aiProcess_FixInfacingNormals or aiProcess_CalcTangentSpace or aiProcess_LimitBoneWeights or
                (if (animation) 0 else aiProcess_PreTransformVertices)
        )
    }
    ...
}
```

Necesitamos un argumento adicional (llamado `animation`) en el método `loadModel` para indicar si estamos cargando un modelo con animaciones o no. En caso afirmativo, no podemos usar el indicador `aiProcess_PreTransformVertices`. Este indicador realiza ciertas transformaciones sobre los datos cargados para situar el modelo en el origen y corregir las coordenadas para que coincidan con el sistema de coordenadas de OpenGL. No podemos utilizar este indicador para modelos animados porque elimina la información de los datos de animación.

Al procesar las mallas, también procesaremos los huesos y pesos asociados para cada vértice, almacenando la lista de huesos para poder construir más adelante las transformaciones necesarias:

```kotlin
object ModelLoader {
    ...
    fun loadModel(modelId: String, modelPath: String, textureCache: TextureCache, flags: Int): Model {
        ...
        val boneList = mutableListOf<Bone>()
        for (i in 0 until numMeshes) {
            val aiMesh = AIMesh.create(aiMeshes.get(i))
            val mesh = processMesh(aiMesh, boneList)
            ...
        }
        ...
    }
    ...
    private fun processMesh(aiMesh: AIMesh, boneList: MutableList<Bone>): Mesh {
        ...
        val animMeshData = processBones(aiMesh, boneList)
        ...
        return Mesh(vertices, normals, tangents, bitangents, textCoords, indices, animMeshData.boneIds, animMeshData.weights)
    }
    ...
}
```

El nuevo método `processBones` se define así:

```kotlin
object ModelLoader {
    ...
    private fun processBones(aiMesh: AIMesh, boneList: MutableList<Bone>): AnimMeshData {
        val boneIds = mutableListOf<Int>()
        val weights = mutableListOf<Float>()

        val weightSet = mutableMapOf<Int, MutableList<VertexWeight>>()
        val numBones = aiMesh.mNumBones()
        val aiBones = aiMesh.mBones()
        for (i in 0 until numBones) {
            val aiBone = AIBone.create(aiBones!!.get(i))
            val id = boneList.size
            val bone = Bone(id, aiBone.mName().dataString(), toMatrix(aiBone.mOffsetMatrix()))
            boneList.add(bone)
            val numWeights = aiBone.mNumWeights()
            val aiWeights = aiBone.mWeights()
            for (j in 0 until numWeights) {
                val aiWeight = aiWeights.get(j)
                val vw = VertexWeight(
                    bone.boneId, aiWeight.mVertexId(),
                    aiWeight.mWeight()
                )
                val vertexWeightList = weightSet.getOrPut(vw.vertexId) { mutableListOf() }
                vertexWeightList.add(vw)
            }
        }

        val numVertices = aiMesh.mNumVertices()
        for (i in 0 until numVertices) {
            val vertexWeightList = weightSet[i]
            val size = vertexWeightList?.size ?: 0
            for (j in 0 until Mesh.MAX_WEIGHTS) {
                if (j < size) {
                    val vw = vertexWeightList!![j]
                    weights.add(vw.weight)
                    boneIds.add(vw.boneId)
                } else {
                    weights.add(0.0f)
                    boneIds.add(0)
                }
            }
        }

        return AnimMeshData(Utils.listFloatToArray(weights), Utils.listIntToArray(boneIds))
    }
    ...
}
```

Este método recorre la definición de huesos de una malla específica, obteniendo sus pesos y rellenando tres listas:

* `boneList`: Contiene una lista de huesos, con sus matrices de desplazamiento (*offset matrices*). Se utilizará más adelante para calcular las transformaciones finales de los huesos. Se ha creado una nueva clase llamada `Bone` para almacenar esa información. Esta lista contendrá los huesos de todas las mallas.
* `boneIds`: Contiene únicamente los identificadores de los huesos para cada vértice del `Mesh`. Los huesos se identifican por su posición al renderizar. Esta lista solo contiene los huesos de un `Mesh` específico.
* `weights`: Contiene los pesos de cada vértice del `Mesh` que se aplicarán a los huesos asociados.

La información obtenida en este método se encapsula en la clase de datos `AnimMeshData` (definida dentro de `ModelLoader`). Las nuevas clases `Bone` y `VertexWeight` también son clases de datos (`data class`). Se definen así:

```kotlin
object ModelLoader {
    ...
    data class AnimMeshData(val weights: FloatArray, val boneIds: IntArray)

    private data class Bone(val boneId: Int, val boneName: String, val offsetMatrix: Matrix4f)

    private data class VertexWeight(val boneId: Int, val vertexId: Int, val weight: Float)
}
```

También hemos creado dos nuevos métodos en la clase `Utils` para transformar una `List` de `Float` y de `Int` en un arreglo:

```kotlin
object Utils {
    ...
    fun listFloatToArray(list: List<Float>?): FloatArray {
        val size = list?.size ?: 0
        val floatArr = FloatArray(size)
        for (i in 0 until size) {
            floatArr[i] = list!![i]
        }
        return floatArr
    }

    fun listIntToArray(list: List<Int>): IntArray {
        return list.toIntArray()
    }
    ...
}
```

Volviendo al método `loadModel`, una vez que hayamos procesado las mallas y los materiales procesaremos los datos de animación (es decir, los diferentes fotogramas clave de animación asociados a cada animación y sus transformaciones). Toda esa información también se almacena en la clase `Model`:

```kotlin
object ModelLoader {
    ...
    fun loadModel(modelId: String, modelPath: String, textureCache: TextureCache, flags: Int): Model {
        ...
        var animations = listOf<Model.Animation>()
        val numAnimations = aiScene.mNumAnimations()
        if (numAnimations > 0) {
            val rootNode = buildNodesTree(aiScene.mRootNode()!!, null)
            val globalInverseTransformation = toMatrix(aiScene.mRootNode()!!.mTransformation()).invert()
            animations = processAnimations(aiScene, boneList, rootNode, globalInverseTransformation)
        }

        aiReleaseImport(aiScene)

        return Model(modelId, materialList, animations)
    }
    ...
}
```

El método `buildNodesTree` es bastante sencillo; simplemente recorre la jerarquía de nodos comenzando desde el nodo raíz y construye un árbol de nodos:

```kotlin
object ModelLoader {
    ...
    private fun buildNodesTree(aiNode: AINode, parentNode: Node?): Node {
        val nodeName = aiNode.mName().dataString()
        val node = Node(nodeName, parentNode, toMatrix(aiNode.mTransformation()))

        val numChildren = aiNode.mNumChildren()
        val aiChildren = aiNode.mChildren()
        for (i in 0 until numChildren) {
            val aiChildNode = AINode.create(aiChildren!!.get(i))
            val childNode = buildNodesTree(aiChildNode, node)
            node.addChild(childNode)
        }
        return node
    }
    ...
}
```

El método `toMatrix` simplemente transforma una matriz de Assimp en una de JOML:

```kotlin
object ModelLoader {
    ...
    private fun toMatrix(aiMatrix4x4: AIMatrix4x4): Matrix4f {
        val result = Matrix4f()
        result.m00(aiMatrix4x4.a1())
        result.m10(aiMatrix4x4.a2())
        result.m20(aiMatrix4x4.a3())
        result.m30(aiMatrix4x4.a4())
        result.m01(aiMatrix4x4.b1())
        result.m11(aiMatrix4x4.b2())
        result.m21(aiMatrix4x4.b3())
        result.m31(aiMatrix4x4.b4())
        result.m02(aiMatrix4x4.c1())
        result.m12(aiMatrix4x4.c2())
        result.m22(aiMatrix4x4.c3())
        result.m32(aiMatrix4x4.c4())
        result.m03(aiMatrix4x4.d1())
        result.m13(aiMatrix4x4.d2())
        result.m23(aiMatrix4x4.d3())
        result.m33(aiMatrix4x4.d4())

        return result
    }
    ...
}
```

El método `processAnimations` se define así:

```kotlin
object ModelLoader {
    ...
    private fun processAnimations(
        aiScene: AIScene,
        boneList: List<Bone>,
        rootNode: Node,
        globalInverseTransformation: Matrix4f
    ): List<Model.Animation> {
        val animations = mutableListOf<Model.Animation>()

        // Procesar todas las animaciones
        val numAnimations = aiScene.mNumAnimations()
        val aiAnimations = aiScene.mAnimations()
        for (i in 0 until numAnimations) {
            val aiAnimation = AIAnimation.create(aiAnimations!!.get(i))
            val maxFrames = calcAnimationMaxFrames(aiAnimation)

            val frames = mutableListOf<Model.AnimatedFrame>()
            val animation = Model.Animation(aiAnimation.mName().dataString(), aiAnimation.mDuration(), frames)
            animations.add(animation)

            for (j in 0 until maxFrames) {
                val boneMatrices = Array(MAX_BONES) { IDENTITY_MATRIX }
                val animatedFrame = Model.AnimatedFrame(boneMatrices)
                buildFrameMatrices(
                    aiAnimation, boneList, animatedFrame, j, rootNode,
                    rootNode.nodeTransformation, globalInverseTransformation
                )
                frames.add(animatedFrame)
            }
        }
        return animations
    }
    ...
}
```

Este método devuelve una `List` de instancias de `Model.Animation`. Recuerda que un modelo puede tener más de una animación, por lo que se almacenan por su índice. Para cada una de estas animaciones construimos una lista de fotogramas de animación (instancias de `Model.AnimatedFrame`), que son esencialmente una lista de las matrices de transformación que se aplicarán a cada uno de los huesos que componen el modelo. Para cada animación calculamos el número máximo de fotogramas llamando al método `calcAnimationMaxFrames`, que se define así:

```kotlin
object ModelLoader {
    ...
    private fun calcAnimationMaxFrames(aiAnimation: AIAnimation): Int {
        var maxFrames = 0
        val numNodeAnims = aiAnimation.mNumChannels()
        val aiChannels = aiAnimation.mChannels()
        for (i in 0 until numNodeAnims) {
            val aiNodeAnim = AINodeAnim.create(aiChannels!!.get(i))
            val numFrames = maxOf(
                aiNodeAnim.mNumPositionKeys(),
                aiNodeAnim.mNumScalingKeys(),
                aiNodeAnim.mNumRotationKeys()
            )
            maxFrames = maxOf(maxFrames, numFrames)
        }

        return maxFrames
    }
    ...
}
```

Antes de continuar revisando los cambios en `ModelLoader`, revisemos los cambios en la clase `Model` para almacenar la información de animación:

```kotlin
class Model(val id: String, val materialList: List<Material>, val animationList: List<Animation>) {
    ...
    val entitiesList: MutableList<Entity> = mutableListOf()
    ...
    data class AnimatedFrame(val boneMatrices: Array<Matrix4f>)

    data class Animation(val name: String, val duration: Double, val frames: List<AnimatedFrame>)
}
```

Como puedes ver, almacenamos la lista de animaciones asociadas al modelo, cada animación definida por un nombre, una duración y una lista de fotogramas de animación, que en esencia solo almacenan las matrices de transformación de huesos que se aplicarán a cada hueso.

De vuelta en `ModelLoader`, cada instancia de `AINodeAnim` define algunas transformaciones que se aplicarán a un nodo del modelo en un fotograma específico. Estas transformaciones, para un nodo concreto, se definen en la instancia `AINodeAnim` en forma de traslaciones de posición, rotaciones y valores de escalado. El detalle aquí es que, por ejemplo, para un nodo específico, los valores de traslación pueden detenerse en un fotograma concreto, pero los valores de rotación y escalado pueden continuar en los fotogramas siguientes. En ese caso, tendremos menos valores de traslación que de rotación o escalado. Por lo tanto, una buena aproximación para calcular el número máximo de fotogramas es usar el valor máximo. El problema se vuelve más complejo porque esto se define por nodo. Un nodo puede definir algunas transformaciones solo para los primeros fotogramas y no aplicar más modificaciones para el resto. En ese caso, siempre debemos usar los últimos valores definidos. Por ello, obtenemos el número máximo entre todas las animaciones asociadas a los nodos.

Volviendo al método `processAnimations`, con esa información estamos listos para iterar sobre los diferentes fotogramas y construir las matrices de transformación para los huesos llamando al método `buildFrameMatrices`. Para cada fotograma comenzamos por el nodo raíz y aplicamos las transformaciones de forma recursiva de arriba abajo en la jerarquía de nodos. El método `buildFrameMatrices` se define así:

```kotlin
object ModelLoader {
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
        val nodeName = node.name
        val aiNodeAnim = findAIAnimNode(aiAnimation, nodeName)
        var nodeTransform = node.nodeTransformation
        if (aiNodeAnim != null) {
            nodeTransform = buildNodeTransformationMatrix(aiNodeAnim, frame)
        }
        val nodeGlobalTransform = Matrix4f(parentTransformation).mul(nodeTransform)

        val affectedBones = boneList.filter { it.boneName == nodeName }
        for (bone in affectedBones) {
            val boneTransform = Matrix4f(globalInverseTransform).mul(nodeGlobalTransform)
                .mul(bone.offsetMatrix)
            animatedFrame.boneMatrices[bone.boneId] = boneTransform
        }

        for (childNode in node.children) {
            buildFrameMatrices(
                aiAnimation, boneList, animatedFrame, frame, childNode, nodeGlobalTransform,
                globalInverseTransform
            )
        }
    }
    ...
}
```

Obtenemos la transformación asociada al nodo. Luego comprobamos si este nodo tiene un nodo de animación asociado. De ser así, necesitamos obtener las transformaciones adecuadas de traslación, rotación y escalado que aplican al fotograma que estamos procesando. Con esa información obtenemos los huesos asociados a ese nodo y actualizamos la matriz de transformación para cada uno de esos huesos en ese fotograma específico multiplicando:

* La matriz de transformación global inversa del modelo (la inversa de la matriz de transformación del nodo raíz).
* La matriz de transformación del nodo.
* La matriz de desplazamiento (*offset matrix*) del hueso.

Después de eso, iteramos sobre los nodos hijos, usando la matriz de transformación del nodo como la matriz padre para esos nodos hijos.

```kotlin
object ModelLoader {
    ...
    private fun buildNodeTransformationMatrix(aiNodeAnim: AINodeAnim, frame: Int): Matrix4f {
        val positionKeys = aiNodeAnim.mPositionKeys()
        val scalingKeys = aiNodeAnim.mScalingKeys()
        val rotationKeys = aiNodeAnim.mRotationKeys()

        var aiVecKey: AIVectorKey
        var vec: AIVector3D

        val nodeTransform = Matrix4f()
        val numPositions = aiNodeAnim.mNumPositionKeys()
        if (numPositions > 0) {
            aiVecKey = positionKeys!!.get(minOf(numPositions - 1, frame))
            vec = aiVecKey.mValue()
            nodeTransform.translate(vec.x(), vec.y(), vec.z())
        }
        val numRotations = aiNodeAnim.mNumRotationKeys()
        if (numRotations > 0) {
            val quatKey = rotationKeys!!.get(minOf(numRotations - 1, frame))
            val aiQuat = quatKey.mValue()
            val quat = Quaternionf(aiQuat.x(), aiQuat.y(), aiQuat.z(), aiQuat.w())
            nodeTransform.rotate(quat)
        }
        val numScalingKeys = aiNodeAnim.mNumScalingKeys()
        if (numScalingKeys > 0) {
            aiVecKey = scalingKeys!!.get(minOf(numScalingKeys - 1, frame))
            vec = aiVecKey.mValue()
            nodeTransform.scale(vec.x(), vec.y(), vec.z())
        }

        return nodeTransform
    }
    ...
}
```

La instancia `AINodeAnim` define un conjunto de claves que contienen información de traslación, rotación y escalado. Estas claves hacen referencia a instantes específicos de tiempo. Asumimos que esa información está ordenada por tiempo y construimos una lista de matrices que contienen la transformación a aplicar en cada fotograma. Como se mencionó antes, algunas de esas transformaciones pueden «detenerse» en un fotograma específico, por lo que debemos usar los últimos valores para los últimos fotogramas.

El método `findAIAnimNode` se define así:

```kotlin
object ModelLoader {
    ...
    private fun findAIAnimNode(aiAnimation: AIAnimation, nodeName: String): AINodeAnim? {
        var result: AINodeAnim? = null
        val numAnimNodes = aiAnimation.mNumChannels()
        val aiChannels = aiAnimation.mChannels()
        for (i in 0 until numAnimNodes) {
            val aiNodeAnim = AINodeAnim.create(aiChannels!!.get(i))
            if (nodeName == aiNodeAnim.mNodeName().dataString()) {
                result = aiNodeAnim
                break
            }
        }
        return result
    }
    ...
}
```

La clase `Mesh` debe actualizarse para asignar los nuevos VBO para los índices de huesos y los pesos de huesos. Verás que usamos un máximo de cuatro pesos (y los índices de huesos asociados por vértice).

```kotlin
class Mesh(
    positions: FloatArray,
    normals: FloatArray,
    tangents: FloatArray,
    bitangents: FloatArray,
    textCoords: FloatArray,
    indices: IntArray,
    boneIndices: IntArray,
    weights: FloatArray
) {
    companion object {
        const val MAX_WEIGHTS = 4
    }

    constructor(
        positions: FloatArray,
        normals: FloatArray,
        tangents: FloatArray,
        bitangents: FloatArray,
        textCoords: FloatArray,
        indices: IntArray
    ) : this(
        positions, normals, tangents, bitangents, textCoords, indices,
        IntArray(MAX_WEIGHTS * positions.size / 3), FloatArray(MAX_WEIGHTS * positions.size / 3)
    )

    init {
        ...
        // Pesos de huesos
        vboId = glGenBuffers()
        vboIdList.add(vboId)
        val weightsBuffer = MemoryUtil.memCallocFloat(weights.size)
        weightsBuffer.put(weights).flip()
        glBindBuffer(GL_ARRAY_BUFFER, vboId)
        glBufferData(GL_ARRAY_BUFFER, weightsBuffer, GL_STATIC_DRAW)
        glEnableVertexAttribArray(5)
        glVertexAttribPointer(5, 4, GL_FLOAT, false, 0, 0)

        // Índices de huesos
        vboId = glGenBuffers()
        vboIdList.add(vboId)
        val boneIndicesBuffer = MemoryUtil.memCallocInt(boneIndices.size)
        boneIndicesBuffer.put(boneIndices).flip()
        glBindBuffer(GL_ARRAY_BUFFER, vboId)
        glBufferData(GL_ARRAY_BUFFER, boneIndicesBuffer, GL_STATIC_DRAW)
        glEnableVertexAttribArray(6)
        glVertexAttribPointer(6, 4, GL_FLOAT, false, 0, 0)
        ...
        MemoryUtil.memFree(weightsBuffer)
        MemoryUtil.memFree(boneIndicesBuffer)
        ...
    }
    ...
}
```

La clase `Node` simplemente almacena los datos asociados a un `AINode` y cuenta con métodos específicos para gestionar sus hijos:

```kotlin
package org.lwjglb.engine.scene

import org.joml.Matrix4f

class Node(
    val name: String,
    val parent: Node?,
    val nodeTransformation: Matrix4f
) {
    val children: MutableList<Node> = mutableListOf()

    fun addChild(node: Node) {
        children.add(node)
    }
}
```

Ahora podemos ver cómo renderizamos modelos animados y cómo pueden coexistir con los estáticos. Comencemos con la clase `SceneRender`. En esta clase solo necesitamos configurar un nuevo uniform para pasar las matrices de huesos (asignadas al fotograma de animación actual) de modo que puedan utilizarse en el shader. Aparte de eso, el renderizado de entidades estáticas y animadas no tiene ningún impacto adicional sobre esta clase.

```kotlin
class SceneRender {
    ...
    private fun createUniforms() {
        ...
        uniformsMap.createUniform("bonesMatrices")
        ...
    }

    fun render(scene: Scene) {
        ...
        for (model in models) {
            val entities = model.entitiesList

            for (material in model.materialList) {
                ...
                for (mesh in material.meshList) {
                    glBindVertexArray(mesh.vaoId)
                    for (entity in entities) {
                        uniformsMap.setUniform("modelMatrix", entity.modelMatrix)
                        val animationData = entity.animationData
                        if (animationData == null) {
                            uniformsMap.setUniform("bonesMatrices", AnimationData.DEFAULT_BONES_MATRICES)
                        } else {
                            uniformsMap.setUniform("bonesMatrices", animationData.currentFrame.boneMatrices)
                        }
                        glDrawElements(GL_TRIANGLES, mesh.numVertices, GL_UNSIGNED_INT, 0)
                    }
                }
            }
        }
    }
    ...
}
```

Para los modelos estáticos, pasaremos un array de matrices establecido en `null`. También necesitamos modificar `UniformsMap` para añadir un nuevo método que configure los valores para un array de matrices:

```kotlin
class UniformsMap {
    ...
    fun setUniform(uniformName: String, matrices: Array<Matrix4f>?) {
        MemoryStack.stackPush().use { stack ->
            val length = matrices?.size ?: 0
            val fb = stack.mallocFloat(16 * length)
            if (matrices != null) {
                for (i in 0 until length) {
                    matrices[i].get(16 * i, fb)
                }
            }
            glUniformMatrix4fv(uniforms[uniformName]!!, false, fb)
        }
    }
}
```

También hemos creado una nueva clase llamada `AnimationData` para controlar la animación actual asignada a una `Entity`:

```kotlin
package org.lwjglb.engine.scene

import org.joml.Matrix4f
import org.lwjglb.engine.graph.Model
import org.lwjglb.engine.graph.ModelLoader

class AnimationData(currentAnimation: Model.Animation) {

    var currentAnimation: Model.Animation = currentAnimation
        set(value) {
            currentFrameIdx = 0
            field = value
        }

    var currentFrameIdx: Int = 0
        private set

    val currentFrame: Model.AnimatedFrame
        get() = currentAnimation.frames[currentFrameIdx]

    fun nextFrame() {
        val nextFrame = currentFrameIdx + 1
        currentFrameIdx = if (nextFrame > currentAnimation.frames.size - 1) {
            0
        } else {
            nextFrame
        }
    }

    companion object {
        val DEFAULT_BONES_MATRICES: Array<Matrix4f> = Array(ModelLoader.MAX_BONES) { Matrix4f().zero() }
    }
}
```

Y, por supuesto, necesitamos modificar la clase `Entity` para mantener una referencia a la instancia de `AnimationData`:

```kotlin
class Entity {
    ...
    var animationData: AnimationData? = null
    ...
}
```

Necesitamos modificar el vertex shader de la escena (`scene.vert`) para poner en juego los datos de animación. Comenzamos definiendo algunas constantes y los nuevos atributos de entrada para los pesos e índices de los huesos (estamos usando cuatro elementos por vértice, así que usamos `vec4` e `ivec4`). También pasamos como uniforme las matrices de huesos asociadas a la animación actual.

```glsl
#version 330

const int MAX_WEIGHTS = 4;
const int MAX_BONES = 150;

layout (location=0) in vec3 position;
layout (location=1) in vec3 normal;
layout (location=2) in vec3 tangent;
layout (location=3) in vec3 bitangent;
layout (location=4) in vec2 texCoord;
layout (location=5) in vec4 boneWeights;
layout (location=6) in ivec4 boneIndices;
...
uniform mat4 bonesMatrices[MAX_BONES];
...
```

En la función `main` iteraremos sobre los pesos de los huesos y modificaremos la posición y las normales usando las matrices designadas por los índices de huesos asociados y moduladas por los pesos correspondientes. Puedes imaginarlo como si cada hueso contribuyera a la modificación de la posición (y de las normales), pero modulada mediante los pesos. Si estamos usando modelos estáticos, los pesos serán cero, por lo que conservaremos los valores originales de posición y normales.

```glsl
...
void main()
{
    vec4 initPos = vec4(0, 0, 0, 0);
    vec4 initNormal = vec4(0, 0, 0, 0);
    vec4 initTangent = vec4(0, 0, 0, 0);
    vec4 initBitangent = vec4(0, 0, 0, 0);

    int count = 0;
    for (int i = 0; i < MAX_WEIGHTS; i++) {
        float weight = boneWeights[i];
        if (weight > 0) {
            count++;
            int boneIndex = boneIndices[i];
            vec4 tmpPos = bonesMatrices[boneIndex] * vec4(position, 1.0);
            initPos += weight * tmpPos;

            vec4 tmpNormal = bonesMatrices[boneIndex] * vec4(normal, 0.0);
            initNormal += weight * tmpNormal;

            vec4 tmpTangent = bonesMatrices[boneIndex] * vec4(tangent, 0.0);
            initTangent += weight * tmpTangent;

            vec4 tmpBitangent = bonesMatrices[boneIndex] * vec4(bitangent, 0.0);
            initBitangent += weight * tmpBitangent;
        }
    }
    if (count == 0) {
        initPos = vec4(position, 1.0);
        initNormal = vec4(normal, 0.0);
        initTangent = vec4(tangent, 0.0);
        initBitangent = vec4(bitangent, 0.0);
    }

    mat4 modelViewMatrix = viewMatrix * modelMatrix;
    vec4 mvPosition =  modelViewMatrix * initPos;
    gl_Position   = projectionMatrix * mvPosition;
    outPosition   = mvPosition.xyz;
    outNormal     = normalize(modelViewMatrix * initNormal).xyz;
    outTangent    = normalize(modelViewMatrix * initTangent).xyz;
    outBitangent  = normalize(modelViewMatrix * initBitangent).xyz;
    outTextCoord  = texCoord;
}
```

La siguiente figura ilustra el proceso.

![Pesos de los huesos](assets/bones_weights.png)

En la clase `Main` necesitamos cargar los modelos con animación y activar el antialiasing. También incrementaremos el fotograma de la animación en cada actualización:

```kotlin
fun main() {
    val main = Main()
    val opts = Window.WindowOptions()
    opts.antiAliasing = true
    val gameEng = Engine("chapter-15", opts, main)
    gameEng.start()
}

class Main : IAppLogic {
    ...
    private lateinit var animationData: AnimationData
    ...
    override fun init(window: Window, scene: Scene, render: Render) {
        val terrainModelId = "terrain"
        val terrainModel = ModelLoader.loadModel(
            terrainModelId, "resources/models/terrain/terrain.obj",
            scene.textureCache, false
        )
        scene.addModel(terrainModel)
        val terrainEntity = Entity("terrainEntity", terrainModelId)
        terrainEntity.scale = 100.0f
        terrainEntity.updateModelMatrix()
        scene.addEntity(terrainEntity)

        val bobModelId = "bobModel"
        val bobModel = ModelLoader.loadModel(
            bobModelId, "resources/models/bob/boblamp.md5mesh",
            scene.textureCache, true
        )
        scene.addModel(bobModel)
        val bobEntity = Entity("bobEntity", bobModelId)
        bobEntity.scale = 0.05f
        bobEntity.updateModelMatrix()
        animationData = AnimationData(bobModel.animationList[0])
        bobEntity.animationData = animationData
        scene.addEntity(bobEntity)

        val sceneLights = SceneLights()
        val ambientLight = sceneLights.ambientLight
        ambientLight.intensity = 0.5f
        ambientLight.setColor(0.3f, 0.3f, 0.3f)

        val dirLight = sceneLights.dirLight
        dirLight.setPosition(0f, 1f, 0f)
        dirLight.intensity = 1.0f
        scene.sceneLights = sceneLights

        val skyBox = SkyBox("resources/models/skybox/skybox.obj", scene.textureCache)
        skyBox.skyBoxEntity.scale = 100f
        skyBox.skyBoxEntity.updateModelMatrix()
        scene.skyBox = skyBox

        scene.fog = Fog(true, Vector3f(0.5f, 0.5f, 0.5f), 0.02f)

        val camera = scene.camera
        camera.setPosition(-1.5f, 3.0f, 4.5f)
        camera.addRotation(Math.toRadians(15.0).toFloat(), Math.toRadians(390.0).toFloat())

        lightAngle = 0f
    }
    ...
    override fun update(window: Window, scene: Scene, diffTimeMillis: Long) {
        animationData.nextFrame()
    }
}
```

Por último, también necesitamos modificar la clase `SkyBox`, ya que el método `loadModel` de la clase `ModelLoader` ha cambiado:

```kotlin
class SkyBox(skyBoxModelPath: String, textureCache: TextureCache) {
    ...
    init {
        skyBoxModel = ModelLoader.loadModel("skybox-model", skyBoxModelPath, textureCache, false)
        ...
    }
}
```

Podrás ver algo como esto:

![Captura de pantalla](assets/screenshot.png)

[Capítulo siguiente](../chapter-16/chapter-16.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-15) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-15)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
