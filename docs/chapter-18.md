# Capítulo 18 - Selección de objetos 3D

Uno de los aspectos clave de todo juego es la capacidad de interactuar con el entorno. Esta capacidad requiere poder seleccionar objetos en la escena 3D. En este capítulo exploraremos cómo se puede lograr esto.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-18).

## Conceptos

Añadiremos la capacidad de seleccionar entidades haciendo clic con el ratón en la pantalla. Para ello, lanzaremos un rayo desde la posición de la cámara (nuestro origen) usando como dirección el punto donde hemos hecho clic con el ratón (transformando de coordenadas del ratón a coordenadas del mundo). Con ese rayo comprobaremos si interseca con las cajas delimitadoras asociadas a cada entidad (es decir, un cubo que envuelve al modelo asociado a una entidad).

![Selección de objetos](assets/object_picking.svg)

Necesitamos implementar los siguientes pasos:

* Asociar una caja delimitadora a cada modelo (de hecho, a cada malla del modelo).
* Transformar las coordenadas del ratón a coordenadas del espacio del mundo para lanzar un rayo desde la posición de la cámara.
* Para cada entidad, iterar sobre las mallas asociadas y comprobar si interseca con el rayo.
* Seleccionaremos la entidad que interseque a la distancia más cercana al rayo.
* Si tenemos una entidad seleccionada, la resaltaremos en el fragment shader.

## Preparación del código

Comenzaremos primero calculando la caja delimitadora para cada malla de los modelos que carguemos. Dejaremos que [assimp](https://github.com/assimp/assimp) haga este trabajo por nosotros añadiendo una bandera adicional al cargar los modelos: `aiProcess_GenBoundingBoxes`. Esta bandera calculará automáticamente una caja delimitadora para cada malla. Esa caja envolverá todas las mallas y estará alineada con los ejes. Es posible que veas el acrónimo «AABB» usado para esto, que significa *Axis Aligned Bounding Box* (caja delimitadora alineada con los ejes). ¿Por qué cajas alineadas con los ejes? Porque simplificará mucho los cálculos de intersección. Al usar esa bandera, [assimp](https://github.com/assimp/assimp) realizará esos cálculos, que estarán disponibles como las esquinas de la caja delimitadora (con coordenadas mínimas y máximas). La siguiente figura muestra cómo se vería para un cubo.

![AABB](assets/aabb.svg)

Una vez habilitado el cálculo, necesitamos recuperar esa información al procesar las mallas:

```kotlin
class ModelLoader {
    ...
    companion object {
        ...
        fun loadModel(
            modelId: String,
            modelPath: String,
            textureCache: TextureCache,
            animation: Boolean
        ): Model {
            return loadModel(
                modelId,
                modelPath,
                textureCache,
                aiProcess_GenSmoothNormals or aiProcess_JoinIdenticalVertices or
                    aiProcess_Triangulate or aiProcess_FixInfacingNormals or
                    aiProcess_CalcTangentSpace or aiProcess_LimitBoneWeights or
                    aiProcess_GenBoundingBoxes or (if (animation) 0 else aiProcess_PreTransformVertices)
            )
        }
        ...
        private fun processMesh(aiMesh: AIMesh, boneList: List<Bone>): Mesh {
            ...
            val aabb = aiMesh.mAABB()!!
            val aabbMin = Vector3f(aabb.mMin().x(), aabb.mMin().y(), aabb.mMin().z())
            val aabbMax = Vector3f(aabb.mMax().x(), aabb.mMax().y(), aabb.mMax().z())

            return Mesh(
                vertices, normals, tangents, bitangents, textCoords, indices,
                animMeshData.boneIds, animMeshData.weights, aabbMin, aabbMax
            )
        }
        ...
    }
}
```

Necesitamos almacenar esa información en la clase `Mesh`:

```kotlin
class Mesh {
    ...
    val aabbMax: Vector3f
    val aabbMin: Vector3f
    ...
    constructor(
        positions: FloatArray,
        normals: FloatArray,
        tangents: FloatArray,
        bitangents: FloatArray,
        textCoords: FloatArray,
        indices: IntArray
    ) : this(
        positions, normals, tangents, bitangents, textCoords, indices,
        IntArray(MAX_WEIGHTS * positions.size / 3),
        FloatArray(MAX_WEIGHTS * positions.size / 3),
        Vector3f(), Vector3f()
    )

    constructor(
        positions: FloatArray,
        normals: FloatArray,
        tangents: FloatArray,
        bitangents: FloatArray,
        textCoords: FloatArray,
        indices: IntArray,
        boneIndices: IntArray,
        weights: FloatArray,
        aabbMin: Vector3f,
        aabbMax: Vector3f
    ) {
        this.aabbMin = aabbMin
        this.aabbMax = aabbMax
        ...
    }
    ...
}
```

Al realizar los cálculos de intersección del rayo necesitaremos las matrices inversas de vista y proyección para transformar desde el espacio de pantalla a coordenadas del espacio del mundo. Por lo tanto, modificaremos las clases `Camera` y `Projection` para calcular automáticamente la inversa de sus respectivas matrices cada vez que se actualicen:

```kotlin
class Camera {
    ...
    val invViewMatrix: Matrix4f
    ...
    init {
        ...
        invViewMatrix = Matrix4f()
        ...
    }
    ...
    private fun recalculate() {
        viewMatrix.identity()
            .rotateX(rotation.x)
            .rotateY(rotation.y)
            .translate(-position.x, -position.y, -position.z)
        invViewMatrix.set(viewMatrix).invert()
    }
    ...
}
```

```kotlin
class Projection(width: Int, height: Int) {
    ...
    val invProjMatrix: Matrix4f
    ...
    init {
        ...
        invProjMatrix = Matrix4f()
        ...
    }
    ...
    fun updateProjMatrix(width: Int, height: Int) {
        projMatrix.setPerspective(FOV, width.toFloat() / height, Z_NEAR, Z_FAR)
        invProjMatrix.set(projMatrix).invert()
    }
}
```

También necesitaremos almacenar la `Entity` seleccionada una vez que hayamos hecho los cálculos; lo haremos en la clase `Scene`:

```kotlin
class Scene {
    ...
    var selectedEntity: Entity? = null
    ...
}
```

Finalmente, crearemos un nuevo uniforme al renderizar la escena que se activará si estamos renderizando una `Entity` que está seleccionada:

```kotlin
class SceneRender {
    ...
    private fun createUniforms() {
        ...
        uniformsMap.createUniform("selected")
    }

    fun render(scene: Scene, shadowRender: ShadowRender) {
        ...
        val selectedEntity = scene.selectedEntity
        for (model in models) {
            val entities = model.entitiesList

            for (material in model.materialList) {
                ...
                for (mesh in material.meshList) {
                    glBindVertexArray(mesh.vaoId)
                    for (entity in entities) {
                        uniformsMap.setUniform(
                            "selected",
                            if (selectedEntity != null && selectedEntity.id == entity.id) 1 else 0
                        )
                        ...
                    }
                    ...
                }
                ...
            }
        }
        ...
    }
    ...
}
```

En el fragment shader (`scene.frag`), simplemente modificaremos la componente azul del fragmento que pertenece a una entidad seleccionada:

```glsl
#version 330
...
uniform int selected;
...
void main() {
    ...
    if (selected > 0) {
        fragColor = vec4(fragColor.x, fragColor.y, 1, 1);
    }
}
```

## Selección de entidades

Ahora podemos continuar con el código para determinar si una `Entity` debe ser seleccionada. En la clase `Main`, en el método `input`, comprobaremos si se ha pulsado el botón izquierdo del ratón. Si es así, invocaremos un nuevo método (`selectEntity`) donde realizaremos los cálculos:

```kotlin
class Main : IAppLogic {
    ...
    override fun input(window: Window, scene: Scene, diffTimeMillis: Long, inputConsumed: Boolean) {
        ...
        if (mouseInput.isLeftButtonPressed) {
            selectEntity(window, scene, mouseInput.currentPos)
        }
        ...
    }
    ...
}
```

El método `selectEntity` comienza así:

```kotlin
class Main : IAppLogic {
    ...
    private fun selectEntity(window: Window, scene: Scene, mousePos: Vector2f) {
        val wdwWidth = window.width
        val wdwHeight = window.height

        val x = (2 * mousePos.x) / wdwWidth - 1.0f
        val y = 1.0f - (2 * mousePos.y) / wdwHeight
        val z = -1.0f

        val invProjMatrix = scene.projection.invProjMatrix
        val mouseDir = Vector4f(x, y, z, 1.0f)
        mouseDir.mul(invProjMatrix)
        mouseDir.z = -1.0f
        mouseDir.w = 0.0f

        val invViewMatrix = scene.camera.invViewMatrix
        mouseDir.mul(invViewMatrix)
        ...
    }
    ...
}
```

Necesitamos calcular ese vector de dirección usando las coordenadas del clic. Pero, ¿cómo pasamos de unas coordenadas $(x,y)$ en el espacio del viewport al espacio del mundo? Repasemos cómo pasamos de coordenadas del espacio del modelo al espacio de vista. Las diferentes transformaciones de coordenadas que se aplican para lograrlo son:

* Pasamos de coordenadas del modelo a coordenadas del mundo usando la matriz de modelo.
* Pasamos de coordenadas del mundo a coordenadas del espacio de vista usando la matriz de vista (que proporciona el efecto de cámara).
* Pasamos de coordenadas de vista al espacio de recorte homogéneo aplicando la matriz de proyección perspectiva.
* Las coordenadas finales de pantalla son calculadas automáticamente por OpenGL por nosotros. Antes de hacerlo, pasa al espacio de dispositivo normalizado (dividiendo las coordenadas $x, y, z$ por la componente $w$) y luego a coordenadas de pantalla $x, y$.

Así que simplemente necesitamos recorrer el camino inverso para llegar desde las coordenadas de pantalla $(x,y)$ a las coordenadas del mundo.

El primer paso es transformar desde coordenadas de pantalla al espacio de dispositivo normalizado. Las coordenadas $(x, y)$ en el espacio del viewport están en el rango $[0, screen width]$ $[0, screen height]$. La esquina superior izquierda de la pantalla tiene una coordenada de $(0, 0)$. Necesitamos transformar eso en coordenadas en el rango $[-1, 1]$.

![Coordenadas de pantalla a espacio de dispositivo normalizado](assets/screen_coordinates.png)

Las matemáticas son sencillas:

$$x = 2 \cdot screen_x / screenwidth - 1$$

$$y = 1 - 2 * screen_y / screenheight$$

Pero, ¿cómo calculamos la componente $z$? La respuesta es sencilla: simplemente le asignamos el valor $-1$, para que el rayo apunte a la distancia visible más lejana (recuerda que en OpenGL, $-1$ apunta hacia la pantalla). Ahora tenemos las coordenadas en el espacio de dispositivo normalizado.

Para continuar con las transformaciones necesitamos convertirlas al espacio de recorte homogéneo. Necesitamos tener la componente $w$, es decir, usar coordenadas homogéneas. Aunque este concepto se presentó en capítulos anteriores, volvamos sobre él. Para representar un punto 3D solo necesitamos las componentes $x$, $y$ y $z$, pero trabajamos continuamente con una componente adicional, la componente $w$. Necesitamos esta componente extra para usar matrices al realizar las distintas transformaciones. Algunas transformaciones no necesitan esa componente extra, pero otras sí. Por ejemplo, la matriz de traslación no funciona si solo tenemos las componentes $x$, $y$ y $z$. Por ello, hemos añadido la componente `w` y le hemos asignado un valor de $1$ para poder trabajar con matrices de 4 por 4.

Además de eso, la mayoría de las transformaciones, o para ser más precisos, la mayoría de las matrices de transformación no alteran la componente $w$. Una excepción a esto es la matriz de proyección. Esta matriz cambia el valor de $w$ para que sea proporcional a la componente $z$.

La transformación desde el espacio de recorte homogéneo a coordenadas de dispositivo normalizadas se logra dividiendo las componentes $x$, $y$ y $z$ por $w$. Como esta componente es proporcional a la componente `z`, esto implica que los objetos distantes se dibujan más pequeños. En nuestro caso necesitamos hacer lo inverso, necesitamos desproyectar, pero dado que lo que estamos calculando es un rayo simplemente podemos ignorar ese paso, establecer la componente $w$ en $1$ y dejar el resto de las componentes en su valor original.

Ahora necesitamos volver al espacio de vista. Esto es fácil: solo tenemos que calcular la inversa de la matriz de proyección y multiplicarla por nuestro vector de 4 componentes. Una vez hecho esto, necesitamos transformarlo al espacio del mundo. De nuevo, solo tenemos que usar la matriz de vista, calcular su inversa y multiplicarla por nuestro vector.

Recuerda que solo nos interesan las direcciones, así que en este caso establecemos la componente $w$ en $0$. También podemos establecer la componente $z$ de nuevo en $-1$, ya que queremos que apunte hacia la pantalla. Una vez hecho esto y aplicada la matriz inversa de vista, tenemos nuestro vector en el espacio del mundo.

El siguiente paso es iterar sobre las entidades con sus mallas asociadas y comprobar si sus cajas delimitadoras intersecan con el rayo que comienza en la posición de la cámara:

```kotlin
class Main : IAppLogic {
    ...
    private fun selectEntity(window: Window, scene: Scene, mousePos: Vector2f) {
        ...
        val min = Vector4f(0.0f, 0.0f, 0.0f, 1.0f)
        val max = Vector4f(0.0f, 0.0f, 0.0f, 1.0f)
        val nearFar = Vector2f()

        var selectedEntity: Entity? = null
        var closestDistance = Float.POSITIVE_INFINITY
        val center = scene.camera.position

        val models = scene.modelMap.values
        val modelMatrix = Matrix4f()
        for (model in models) {
            val entities = model.entitiesList
            for (entity in entities) {
                modelMatrix.translate(entity.position).scale(entity.scale)
                for (material in model.materialList) {
                    for (mesh in material.meshList) {
                        val aabbMin = mesh.aabbMin
                        min.set(aabbMin.x, aabbMin.y, aabbMin.z, 1.0f)
                        min.mul(modelMatrix)
                        val aabMax = mesh.aabbMax
                        max.set(aabMax.x, aabMax.y, aabMax.z, 1.0f)
                        max.mul(modelMatrix)
                        if (Intersectionf.intersectRayAab(
                                center.x, center.y, center.z, mouseDir.x, mouseDir.y, mouseDir.z,
                                min.x, min.y, min.z, max.x, max.y, max.z, nearFar
                            ) && nearFar.x < closestDistance
                        ) {
                            closestDistance = nearFar.x
                            selectedEntity = entity
                        }
                    }
                }
                modelMatrix.identity()
            }
        }

        scene.selectedEntity = selectedEntity
    }
    ...
}
```

Definimos una variable llamada `closestDistance`. Esta variable contendrá la distancia más cercana. Para los elementos del juego que intersequen, se calculará la distancia desde la cámara hasta el punto de intersección; si es menor que el valor almacenado en `closestDistance`, entonces este elemento será el nuevo candidato. Necesitamos trasladar y escalar la caja delimitadora de cada malla. No podemos usar la matriz de modelo tal cual está porque también tendría en cuenta la rotación (no queremos eso ya que queremos que la caja esté alineada con los ejes). Por eso solo aplicamos traslación y escalado usando los datos de la entidad para construir una matriz de modelo. Pero, ¿cómo calculamos la intersección? Aquí es donde la gloriosa biblioteca [JOML](https://github.com/JOML-CI/JOML) viene al rescate. Estamos usando la clase `Intersectionf` de [JOML](https://github.com/JOML-CI/JOML), que proporciona varios métodos para calcular intersecciones en 2D y 3D. En concreto, estamos usando el método `intersectRayAab`.

Este método implementa el algoritmo que comprueba la intersección para cajas alineadas con los ejes (*Axis Aligned Boxes*). Puedes consultar los detalles, como se indica en la documentación de JOML, [aquí](http://people.csail.mit.edu/amy/papers/box-jgt.pdf).

El método comprueba si un rayo, definido por un origen y una dirección, interseca una caja, definida por una esquina mínima y una esquina máxima. Como se ha dicho antes, este algoritmo es válido porque nuestros cubos están alineados con los ejes; si estuvieran rotados, este método no funcionaría. Además de eso, cuando se tienen animaciones puede que necesites tener diferentes cajas delimitadoras por fotograma de animación (assimp calcula la caja delimitadora para la pose de enlace o *binding pose*). El método `intersectRayAab` recibe los siguientes parámetros:

* Un origen: en nuestro caso, será la posición de nuestra cámara.
* Una dirección: es el rayo que apunta a las coordenadas del ratón (en el espacio del mundo).
* La esquina mínima de la caja.
* La esquina máxima. Se explica por sí sola.
* Un vector de resultado. Contendrá las distancias cercana (*near*) y lejana (*far*) de los puntos de intersección.

El método devolverá `true` si hay una intersección. Si es `true`, comprobamos la distancia más cercana y la actualizamos si es necesario, y almacenamos una referencia al candidato seleccionado.

Obviamente, el método presentado aquí dista mucho de ser óptimo, pero te dará las bases para desarrollar métodos más sofisticados por tu cuenta. Algunas partes de la escena podrían descartarse fácilmente, como los objetos detrás de la cámara, ya que no van a ser intersecados. Además de eso, quizá quieras ordenar tus elementos según la distancia a la cámara para acelerar los cálculos.

Modificaremos la clase `Main` para mostrar dos cubos girando con el fin de ilustrar la técnica:

```kotlin
fun main() {
    ...
    val gameEng = Engine("chapter-18", opts, main)
    ...
}

class Main : IAppLogic {
    ...
    private lateinit var cubeEntity1: Entity
    private lateinit var cubeEntity2: Entity
    ...
    private var rotation = 0.0f
    ...
    override fun init(window: Window, scene: Scene, render: Render) {
        ...
        val cubeModel = ModelLoader.loadModel(
            "cube-model", "resources/models/cube/cube.obj",
            scene.textureCache, false
        )
        scene.addModel(cubeModel)
        cubeEntity1 = Entity("cube-entity-1", cubeModel.id)
        cubeEntity1.setPosition(0f, 2f, -1f)
        scene.addEntity(cubeEntity1)

        cubeEntity2 = Entity("cube-entity-2", cubeModel.id)
        cubeEntity2.setPosition(-2f, 2f, -1f)
        scene.addEntity(cubeEntity2)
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
```

Podrás ver cómo los cubos se renderizan en azul cuando se hace clic sobre ellos con el ratón:

![Cubo seleccionado](assets/chapter-18_screenshot.png)

[Siguiente capítulo](../chapter-19/chapter-19.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-18) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-18)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
