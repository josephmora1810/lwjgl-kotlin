# Capítulo 06 - Pasando a 3D

En este capítulo sentaremos las bases para los modelos 3D y explicaremos el concepto de transformaciones de modelo para renderizar nuestra primera figura 3D: un cubo giratorio.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-06).

## Modelos y entidades

Definamos primero el concepto de un modelo 3D. Hasta ahora, hemos estado trabajando con mallas (una colección de vértices). Un modelo es una estructura que agrupa vértices, colores, texturas y materiales. Un modelo puede estar compuesto por varias mallas y puede ser utilizado por varias entidades del juego. Una entidad del juego representa a un jugador, un enemigo, un obstáculo o cualquier cosa que forme parte de la escena 3D. En este libro asumiremos que una entidad siempre está relacionada con un modelo (aunque puedes tener entidades que no se renderizan y, por lo tanto, no pueden tener un modelo). Una entidad tiene datos específicos, como una posición, que debemos usar al renderizar. Verás más adelante que iniciamos el proceso de renderizado obteniendo los modelos y luego dibujando las entidades asociadas a ese modelo. Esto se debe a la eficiencia: dado que varias entidades pueden compartir el mismo modelo, es mejor configurar una sola vez los elementos que pertenecen al modelo y posteriormente manejar los datos que son específicos de cada entidad.

La clase que representa un modelo se llama, obviamente, `Model` y se define así:

```kotlin
package org.lwjglb.engine.graph

import org.lwjglb.engine.scene.Entity

class Model(
    val id: String,
    val meshList: List<Mesh>
) {
    val entitiesList: MutableList<Entity> = ArrayList()

    fun cleanup() {
        meshList.forEach(Mesh::cleanup)
    }
}
```

Como puedes ver, un modelo, por ahora, almacena una lista de instancias de `Mesh` y tiene un identificador único. Además de eso, almacenamos la lista de entidades del juego (modeladas por la clase `Entity`) que están asociadas a ese modelo. Si vas a crear un motor completo, es posible que quieras almacenar esas relaciones en otro lugar (no en el modelo), pero, por simplicidad, almacenaremos esos enlaces en la clase `Model`. De esta manera, el proceso de renderizado será más sencillo.

Para representar modelos en una escena 3D, nos gustaría ofrecer soporte para algunas operaciones básicas:

* Traslación: mover un objeto en alguna dirección una cierta cantidad.
* Rotación: rotar un objeto un cierto ángulo alrededor de cualquiera de los tres ejes.
* Escalado: ajustar el tamaño de un objeto.

![Transformaciones](assets/transformations.png)

Las operaciones descritas anteriormente se conocen como transformaciones. Probablemente adivinaste —correctamente— que la forma en que lograremos esto es multiplicando nuestras coordenadas por una secuencia de matrices: una para realizar una traslación, una para rotación y una para escalado. Esas tres matrices se combinarán en una sola matriz llamada matriz de transformación y se pasarán como un *uniform* a nuestro *vertex shader*.

Por lo general, los modelos 3D existen en su propio espacio. Un artista 3D probablemente elegiría modelar un panqueque con el centro del panqueque en el origen y los lados planos apuntando directamente hacia arriba y hacia abajo. Sin embargo, cuando colocas el modelo en tu escena, es posible que quieras que esté en otro lugar, como sobre una plancha o en el aire, dándose la vuelta. ¡Incluso podrías querer más de uno! En ese caso, sería útil que, en lugar de tener un archivo 3D diferente para cada panqueque distinto, simplemente tuviéramos un único archivo de panqueque que renderizamos en diferentes posiciones para cada panqueque diferente que queramos renderizar. Por eso las matrices de modelo son tan estándar: creación de modelos más sencilla, colocación más fácil del modelo en el espacio y la capacidad de tener más de una instancia de un modelo estático.

Tal matriz, compuesta por tres transformaciones, aparecerá dos veces: una vez para la matriz de mundo (*world matrix*), usada para convertir las coordenadas de los vértices de tu modelo (tu panqueque centrado y orientado verticalmente) al lugar donde quieres que estén en tu espacio 3D (un panqueque volando por el aire); y una vez para la matriz de proyección, o matriz de vista, para renderizar las formas en 3D. Este segundo uso se tratará más adelante, en el capítulo 8. Por ahora, preocupémonos únicamente de la matriz de mundo.

Esa matriz de mundo se calculará de la siguiente manera:

$$
World Matrix=\left[Translation Matrix\right]\left[Rotation Matrix\right]\left[Scale Matrix\right]
$$

Las matrices de transformación se aplican de derecha a izquierda. Así que aquí, primero se escalan las coordenadas, luego se rotan y después se trasladan. Aunque el orden de las matrices de rotación y escalado no importa, queremos que la matriz de traslación sea la última: dado que estamos rotando alrededor del origen, ¡la posición del objeto también se rotaría!

Si incluimos nuestra matriz de proyección en la matriz de transformación, quedaría así:

$$
\begin{array}{lcl} Transf & = & \left[Proj Matrix\right]\left[Translation Matrix\right]\left[Rotation Matrix\right]\left[Scale Matrix\right] \\ & = & \left[Proj Matrix\right]\left[World Matrix\right] \end{array}
$$

La matriz de traslación se define así:

$$
\begin{bmatrix} 1 & 0 & 0 & dx \\ 0 & 1 & 0 & dy \\ 0 & 0 & 1 & dz \\ 0 & 0 & 0 & 1 \end{bmatrix}
$$

Parámetros de la matriz de traslación:

* dx: desplazamiento a lo largo del eje x.
* dy: desplazamiento a lo largo del eje y.
* dz: desplazamiento a lo largo del eje z.

La matriz de escalado se define así:

$$
\begin{bmatrix} sx & 0 & 0 & 0 \\ 0 & sy & 0 & 0 \\ 0 & 0 & sz & 0 \\ 0 & 0 & 0 & 1 \end{bmatrix}
$$

Parámetros de la matriz de escalado:

* sx: escalado a lo largo del eje x.
* sy: escalado a lo largo del eje y.
* sz: escalado a lo largo del eje z.

La matriz de rotación es mucho más compleja. Pero ten en cuenta que puede construirse multiplicando 3 matrices de rotación, una para cada eje, o aplicando un cuaternión (más sobre esto más adelante).

Ahora, definamos la clase `Entity`:

```kotlin
package org.lwjglb.engine.scene

import org.joml.*

class Entity(
    val id: String,
    val modelId: String
) {
    val modelMatrix = Matrix4f()
    val position = Vector3f()
    val rotation = Quaternionf()
    var scale = 1f

    fun setPosition(x: Float, y: Float, z: Float) {
        position.x = x
        position.y = y
        position.z = z
    }

    fun setRotation(x: Float, y: Float, z: Float, angle: Float) {
        rotation.fromAxisAngleRad(x, y, z, angle)
    }

    fun updateModelMatrix() {
        modelMatrix.translationRotateScale(position, rotation, scale)
    }
}
```

Como puedes ver, una instancia de `Entity` tiene un ID único y define atributos para su posición (como un vector de 3 componentes), su escala (simplemente un `Float`, asumiremos que escalamos uniformemente en los tres ejes) y su rotación (como un cuaternión). Podríamos haber almacenado la información de rotación guardando ángulos de rotación para cabeceo (*pitch*), guiñada (*yaw*) y alabeo (*roll*), pero en su lugar estamos usando un extraño objeto matemático, llamado cuaternión, del que quizá no hayas oído hablar. El problema de usar ángulos de rotación es el llamado bloqueo de cardán (*gimbal lock*). Al aplicar rotaciones usando estos ángulos (llamados ángulos de Euler) podemos terminar alineando dos ejes de rotación y perdiendo grados de libertad, lo que resulta en la incapacidad de rotar adecuadamente un objeto. Los cuaterniones no tienen este problema. En lugar de que yo intente explicar mal qué son los cuaterniones, permíteme enlazarte a una excelente [entrada de blog](https://www.3dgep.com/understanding-quaternions/) que explica todos los conceptos detrás de ellos. Sin embargo, todo lo que necesitas saber sobre los cuaterniones es que representan una rotación sin tener los mismos inconvenientes que los ángulos de Euler.

Todas las transformaciones aplicadas a un modelo se definen mediante una matriz de 4x4; por lo tanto, una instancia de `Model` almacena una instancia de `Matrix4f` para esta transformación. Se construye automáticamente usando el método `translationRotateScale` de JOML (que recibe posición, escala y rotación). Pero tendremos que llamar al método `updateModelMatrix` cada vez que modifiquemos los atributos de una instancia de `Model`, para actualizar esa matriz.

## Otros cambios en el código

Necesitamos cambiar la clase `Scene` para almacenar modelos en lugar de instancias de `Mesh`. Además, necesitamos añadir soporte para vincular instancias de `Entity` con modelos para que podamos renderizarlas más adelante.

```kotlin
package org.lwjglb.engine.scene

import org.lwjglb.engine.graph.Model

class Scene(width: Int, height: Int) {

    val modelMap: MutableMap<String, Model> = HashMap()
    val projection = Projection(width, height)

    fun addEntity(entity: Entity) {
        val modelId = entity.modelId
        val model = modelMap[modelId]
            ?: throw RuntimeException("Could not find model [$modelId]")
        model.entitiesList.add(entity)
    }

    fun addModel(model: Model) {
        modelMap[model.id] = model
    }

    fun cleanup() {
        modelMap.values.forEach(Model::cleanup)
    }

    fun resize(width: Int, height: Int) {
        projection.updateProjMatrix(width, height)
    }
}
```

Ahora necesitamos modificar un poco la clase `SceneRender`. Lo primero que debemos hacer es pasar la información de la matriz de modelo al shader a través de un *uniform*. Por lo tanto, crearemos un nuevo *uniform* llamado `modelMatrix` en el *vertex shader* y, en consecuencia, obtendremos su ubicación en el método `createUniforms`.

```kotlin
class SceneRender {
    ...
    private fun createUniforms() {
        ...
        uniformsMap.createUniform("modelMatrix")
    }
    ...
}
```

El siguiente paso es modificar el método `render` para cambiar cómo accedemos a los modelos y configurar adecuadamente el *uniform* de la matriz de modelo:

```kotlin
class SceneRender {
    ...
    fun render(scene: Scene) {
        shaderProgram.bind()

        uniformsMap.setUniform("projectionMatrix", scene.projection.projMatrix)

        val models = scene.modelMap.values
        for (model in models) {
            model.meshList.forEach { mesh ->
                glBindVertexArray(mesh.vaoId)
                val entities = model.entitiesList
                for (entity in entities) {
                    uniformsMap.setUniform("modelMatrix", entity.modelMatrix)
                    glDrawElements(GL_TRIANGLES, mesh.numVertices, GL_UNSIGNED_INT, 0)
                }
            }
        }

        glBindVertexArray(0)

        shaderProgram.unbind()
    }
    ...
}
```

Como puedes ver, iteramos sobre los modelos, luego sobre sus mallas, vinculando su VAO y después obtenemos las entidades asociadas. Para cada entidad, antes de invocar la llamada de dibujo, rellenamos el *uniform* `modelMatrix` con los datos apropiados.

El siguiente paso es modificar el *vertex shader* para usar el *uniform* `modelMatrix`.

```glsl
#version 330

layout (location=0) in vec3 position;
layout (location=1) in vec3 color;

out vec3 outColor;

uniform mat4 projectionMatrix;
uniform mat4 modelMatrix;

void main()
{
    gl_Position = projectionMatrix * modelMatrix * vec4(position, 1.0);
    outColor = color;
}
```

Como puedes ver, el código es exactamente el mismo. Estamos usando el *uniform* para proyectar correctamente nuestras coordenadas teniendo en cuenta nuestro *frustum*, posición, escala y rotación. Otro aspecto importante sobre el que reflexionar es: ¿por qué no pasamos las matrices de traslación, rotación y escalado en lugar de combinarlas en una matriz de mundo? La razón es que debemos intentar limitar el número de matrices que usamos en nuestros shaders. Además, ten en cuenta que la multiplicación de matrices que hacemos en nuestro shader se realiza una vez por cada vértice. La matriz de proyección no cambia entre llamadas de renderizado y la matriz de mundo no cambia por instancia de `Entity`. Si pasáramos las matrices de traslación, rotación y escalado de forma independiente, estaríamos haciendo muchas más multiplicaciones de matrices. Piensa en un modelo con toneladas de vértices: eso supone un montón de operaciones adicionales.

Pero ahora podrías pensar que, si la matriz de modelo no cambia por instancia de `Entity`, ¿por qué no hicimos la multiplicación de matrices en nuestra clase Kotlin? Podríamos multiplicar la matriz de proyección y la matriz de modelo una sola vez por `Entity` y enviarla como un único *uniform*. En ese caso estaríamos ahorrando muchas más operaciones, ¿verdad? La respuesta es que ese es un punto válido por ahora, pero cuando añadamos más características a nuestro motor de juego necesitaremos operar de todos modos con coordenadas del mundo en los shaders, así que es mejor manejar esas dos matrices de forma independiente.

Por último, otro aspecto muy importante a destacar es el orden de multiplicación de las matrices. Primero debemos multiplicar la información de posición por la matriz de modelo, es decir, transformamos las coordenadas del modelo al espacio del mundo. Después de eso, aplicamos la proyección. Ten en cuenta que la multiplicación de matrices no es conmutativa, por lo que el orden es muy importante.

Ahora necesitamos modificar la clase `Main` para adaptarla a la nueva forma de cargar modelos y entidades, así como a las coordenadas e índices de un cubo 3D.

```kotlin
fun main() {
    ...
    val gameEng = Engine("chapter-06", Window.WindowOptions(), main)
    ...
}

class Main : IAppLogic {

    private lateinit var cubeEntity: Entity
    private val displInc = Vector4f()
    private var rotation = 0f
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
        )
        val colors = floatArrayOf(
            0.5f, 0.0f, 0.0f,
            0.0f, 0.5f, 0.0f,
            0.0f, 0.0f, 0.5f,
            0.0f, 0.5f, 0.5f,
            0.5f, 0.0f, 0.0f,
            0.0f, 0.5f, 0.0f,
            0.0f, 0.0f, 0.5f,
            0.0f, 0.5f, 0.5f,
        )
        val indices = intArrayOf(
            // Cara frontal
            0, 1, 3, 3, 1, 2,
            // Cara superior
            4, 0, 3, 5, 4, 3,
            // Cara derecha
            3, 2, 7, 5, 3, 7,
            // Cara izquierda
            6, 1, 0, 6, 0, 4,
            // Cara inferior
            2, 1, 6, 2, 6, 7,
            // Cara trasera
            7, 6, 4, 7, 4, 5,
        )
        val meshList = ArrayList<Mesh>()
        val mesh = Mesh(positions, colors, indices)
        meshList.add(mesh)
        val cubeModelId = "cube-model"
        val model = Model(cubeModelId, meshList)
        scene.addModel(model)

        cubeEntity = Entity("cube-entity", cubeModelId)
        cubeEntity.setPosition(0f, 0f, -2f)
        scene.addEntity(cubeEntity)
    }
    ...
}
```

Para dibujar un cubo solo necesitamos definir ocho vértices. Definiremos los nuevos vértices en el arreglo `positions`, asegurándonos de mantener la longitud del arreglo `colors` en 8.

![Coordenadas del cubo](assets/cube_coords.png)

Dado que un cubo está formado por seis caras, necesitamos dibujar doce triángulos (dos por cara), por lo que debemos actualizar el arreglo `indices`. Recuerda que los triángulos deben definirse en sentido antihorario. Hacer esto a mano es tedioso y es fácil equivocarse. Aquí tienes cómo hacerlo: pon siempre delante de ti la cara para la que quieres definir los índices. Luego, identifica los vértices y dibuja los triángulos en sentido antihorario. Finalmente, creamos un modelo con una sola malla y una entidad asociada a ese modelo.

Primero usaremos el método `input` para modificar la posición del cubo usando las flechas de dirección y su escala usando las teclas `Z` y `X`. Solo necesitamos detectar la tecla que se ha presionado, actualizar la posición y/o escala de la entidad del cubo y, finalmente, actualizar su matriz de modelo.

```kotlin
class Main : IAppLogic {
    ...
    override fun input(window: Window, scene: Scene, diffTimeMillis: Long) {
        displInc.zero()
        if (window.isKeyPressed(GLFW_KEY_UP)) {
            displInc.y = 1f
        } else if (window.isKeyPressed(GLFW_KEY_DOWN)) {
            displInc.y = -1f
        }
        if (window.isKeyPressed(GLFW_KEY_LEFT)) {
            displInc.x = -1f
        } else if (window.isKeyPressed(GLFW_KEY_RIGHT)) {
            displInc.x = 1f
        }
        if (window.isKeyPressed(GLFW_KEY_A)) {
            displInc.z = -1f
        } else if (window.isKeyPressed(GLFW_KEY_Q)) {
            displInc.z = 1f
        }
        if (window.isKeyPressed(GLFW_KEY_Z)) {
            displInc.w = -1f
        } else if (window.isKeyPressed(GLFW_KEY_X)) {
            displInc.w = 1f
        }

        displInc.mul(diffTimeMillis / 1000.0f)

        val entityPos = cubeEntity.position
        cubeEntity.setPosition(displInc.x + entityPos.x, displInc.y + entityPos.y, displInc.z + entityPos.z)
        cubeEntity.scale = cubeEntity.scale + displInc.w
        cubeEntity.updateModelMatrix()
    }
    ...
}
```

Para ver mejor el cubo, haremos que el modelo en la clase `Main` rote a lo largo de los tres ejes. Haremos esto en el método `update`.

```kotlin
class Main : IAppLogic {
    ...
    override fun update(window: Window, scene: Scene, diffTimeMillis: Long) {
        rotation += 1.5f
        if (rotation > 360) {
            rotation = 0f
        }
        cubeEntity.setRotation(1f, 1f, 1f, Math.toRadians(rotation.toDouble()).toFloat())
        cubeEntity.updateModelMatrix()
    }
    ...
}
```

Y eso es todo. ¡Ahora somos capaces de mostrar un cubo 3D giratorio! Ya puedes compilar y ejecutar tu ejemplo y obtendrás algo como esto.

![Cubo sin prueba de profundidad](assets/cube_no_depth_test.png)

Hay algo extraño con este cubo. Algunas caras no se están pintando correctamente. ¿Qué está pasando? La razón por la que el cubo tiene este aspecto es que los triángulos que componen el cubo se están dibujando en una especie de orden aleatorio. Los píxeles que están lejos deberían dibujarse antes que los píxeles que están más cerca. Esto no está ocurriendo ahora mismo y, para lograrlo, debemos habilitar la prueba de profundidad (*depth testing*).

Esto se puede hacer en el constructor de la clase `Render`:

```kotlin
class Render {
    ...
    init {
        GL.createCapabilities()
        glEnable(GL_DEPTH_TEST)
        ...
    }
    ...
}
```

¡Ahora nuestro cubo se está renderizando correctamente!

![Cubo con prueba de profundidad](assets/cube_depth_test.png)

[Capítulo siguiente](../chapter-07/chapter-07.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-06) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-06)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
