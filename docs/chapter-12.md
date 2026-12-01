# Capítulo 12 - Sky Box

En este capítulo veremos cómo crear un *sky box* (caja de cielo). Un *skybox* nos permitirá establecer un fondo para dar la ilusión de que nuestro mundo 3D es más grande. Ese fondo envuelve la posición de la cámara y cubre todo el espacio. La técnica que vamos a usar aquí consiste en construir un gran cubo que se mostrará alrededor de la escena 3D, es decir, el centro de la posición de la cámara será el centro del cubo. Los lados de ese cubo se envolverán con una textura con colinas, un cielo azul y nubes mapeadas de tal manera que la imagen parezca un paisaje continuo.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-12).

## Sky Box

La siguiente imagen ilustra el concepto de *skybox*.

![Sky Box](assets/skybox.png)

El proceso de crear un *sky box* se puede resumir en los siguientes pasos:

* Crear un cubo grande.
* Aplicar una textura sobre él que proporcione la ilusión de que estamos viendo un paisaje gigante sin bordes.
* Renderizar el cubo de modo que sus caras estén a una gran distancia y su origen se encuentre en el centro de la cámara.

Comenzaremos creando una nueva clase llamada `SkyBox` con un constructor que recibe la ruta al modelo 3D que contiene el cubo del *sky box* (con su textura) y una referencia a la caché de texturas. Esta clase cargará ese modelo y creará una instancia de `Entity` asociada a dicho modelo. La definición de la clase `SkyBox` es la siguiente.

```kotlin
package org.lwjglb.engine.scene

import org.lwjglb.engine.graph.*

class SkyBox(skyBoxModelPath: String, textureCache: TextureCache) {

    val skyBoxModel: Model = ModelLoader.loadModel("skybox-model", skyBoxModelPath, textureCache)
    val skyBoxEntity: Entity = Entity("skyBoxEntity-entity", skyBoxModel.id)
}
```

Guardaremos una referencia a la clase `SkyBox` en la clase `Scene`:

```kotlin
class Scene {
    ...
    var skyBox: SkyBox? = null
    ...
}
```

El siguiente paso es crear otro conjunto de *shaders* de vértices y de fragmentos para el *sky box*. Pero, ¿por qué no reutilizar los *shaders* de la escena que ya tenemos? La respuesta es que, en realidad, los *shaders* que necesitaremos para el *skybox* son una versión simplificada de esos *shaders*. Por ejemplo, no aplicaremos luces al *sky box*. A continuación puedes ver el *shader* de vértices del *sky box* (`skybox.vert`).

```glsl
#version 330

layout (location=0) in vec3 position;
layout (location=1) in vec3 normal;
layout (location=2) in vec2 texCoord;

out vec2 outTextCoord;

uniform mat4 projectionMatrix;
uniform mat4 viewMatrix;
uniform mat4 modelMatrix;

void main()
{
    gl_Position = projectionMatrix * viewMatrix * modelMatrix * vec4(position, 1.0);
    outTextCoord = texCoord;
}
```

Puedes ver que seguimos usando la matriz de modelo. Como vamos a escalar el *skybox*, necesitamos la matriz de modelo. Es posible que veas otras implementaciones que aumentan el tamaño del cubo que modela el *sky box* al inicio y no necesitan multiplicar la matriz de modelo y la matriz de vista. Hemos elegido este enfoque porque es más flexible y nos permite cambiar el tamaño del *skybox* en tiempo de ejecución, aunque puedes cambiar fácilmente al otro enfoque si lo deseas.

El *shader* de fragmentos (`skybox.frag`) también es muy sencillo: simplemente obtenemos el color de una textura o de un color difuso.

```glsl
#version 330

in vec2 outTextCoord;
out vec4 fragColor;

uniform vec4 diffuse;
uniform sampler2D txtSampler;
uniform int hasTexture;

void main()
{
    if (hasTexture == 1) {
        fragColor = texture(txtSampler, outTextCoord);
    } else {
        fragColor = diffuse;
    }
}
```

Crearemos una nueva clase llamada `SkyBoxRender` para usar esos *shaders* y realizar el renderizado. La clase comienza creando el programa de *shaders* y configurando los *uniforms* necesarios.

```kotlin
package org.lwjglb.engine.graph

import org.joml.Matrix4f
import org.lwjgl.opengl.GL20.*
import org.lwjgl.opengl.GL30.glBindVertexArray
import org.lwjglb.engine.scene.*

class SkyBoxRender {

    private val shaderProgram: ShaderProgram
    private lateinit var uniformsMap: UniformsMap
    private val viewMatrix: Matrix4f

    init {
        val shaderModuleDataList = listOf(
            ShaderProgram.ShaderModuleData("resources/shaders/skybox.vert", GL_VERTEX_SHADER),
            ShaderProgram.ShaderModuleData("resources/shaders/skybox.frag", GL_FRAGMENT_SHADER)
        )
        shaderProgram = ShaderProgram(shaderModuleDataList)
        viewMatrix = Matrix4f()
        createUniforms()
    }
    ...
}
```

El método `createUniforms` se define así:

```kotlin
class SkyBoxRender {
    ...
    private fun createUniforms() {
        uniformsMap = UniformsMap(shaderProgram.programId)
        uniformsMap.createUniform("projectionMatrix")
        uniformsMap.createUniform("viewMatrix")
        uniformsMap.createUniform("modelMatrix")
        uniformsMap.createUniform("diffuse")
        uniformsMap.createUniform("txtSampler")
        uniformsMap.createUniform("hasTexture")
    }
    ...
}
```

Simplemente creamos algunos *uniforms* para almacenar los datos que necesitaremos durante el renderizado. El siguiente paso es crear un nuevo método `render` para el *skybox* que será invocado en el método de renderizado global.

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

        val skyBoxModel = skyBox.skyBoxModel
        val skyBoxEntity = skyBox.skyBoxEntity
        val textureCache = scene.textureCache
        for (material in skyBoxModel.materialList) {
            val texture = textureCache.getTexture(material.texturePath)
            glActiveTexture(GL_TEXTURE0)
            texture.bind()

            uniformsMap.setUniform("diffuse", material.diffuseColor)
            uniformsMap.setUniform(
                "hasTexture",
                if (texture.texturePath == TextureCache.DEFAULT_TEXTURE) 0 else 1
            )

            for (mesh in material.meshList) {
                glBindVertexArray(mesh.vaoId)

                uniformsMap.setUniform("modelMatrix", skyBoxEntity.modelMatrix)
                glDrawElements(GL_TRIANGLES, mesh.numVertices, GL_UNSIGNED_INT, 0)
            }
        }

        glBindVertexArray(0)

        shaderProgram.unbind()
    }
}
```

Verás que estamos modificando la matriz de vista antes de cargar esos datos en el *uniform* asociado. Recuerda que cuando movemos la cámara, lo que realmente estamos haciendo es mover todo el mundo. Por lo tanto, si simplemente multiplicamos la matriz de vista tal como está, el *skybox* se desplazará cuando la cámara se mueva. Pero no queremos esto: queremos fijarlo en las coordenadas de origen en (0, 0, 0). Esto se logra poniendo a 0 las partes de la matriz de vista que contienen los incrementos de traslación (los componentes `m30`, `m31` y `m32`). Podrías pensar que podrías evitar usar la matriz de vista por completo, ya que el *sky box* debe permanecer fijo en el origen. En ese caso, verías que el *skybox* no rota con la cámara, lo cual no es lo que queremos. Necesitamos que rote, pero que no se traslade. Para renderizar el *skybox*, simplemente configuramos los *uniforms* y renderizamos el cubo asociado al *sky box*.

Finalmente, definimos un método `cleanup` para liberar los recursos adecuadamente:

```kotlin
class SkyBoxRender {
    ...
    fun cleanup() {
        shaderProgram.cleanup()
    }
    ...
}
```

En la clase `Render` solo necesitamos instanciar la clase `SkyBoxRender` e invocar el método de renderizado:

```kotlin
class Render(window: Window) {
    ...
    private val skyBoxRender: SkyBoxRender
    ...

    init {
        ...
        skyBoxRender = SkyBoxRender()
    }

    fun render(window: Window, scene: Scene) {
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        glViewport(0, 0, window.width, window.height)

        skyBoxRender.render(scene)
        sceneRender.render(scene)
        guiRender.render(scene)
    }
    ...
}
```

Puedes ver que renderizamos primero el *sky box*. Esto es para que los modelos 3D con transparencias se mezclen con el *skybox* y no con un fondo negro.

Por último, en la clase `Main` simplemente configuramos el *sky box* en la escena y creamos un conjunto de losetas para dar la ilusión de un terreno infinito. Configuramos un bloque de losetas que se mueven junto con la posición de la cámara para que siempre se muestren.

```kotlin
class Main : IAppLogic {
    ...
    private lateinit var terrainEntities: Array<Array<Entity>>

    override fun init(window: Window, scene: Scene, render: Render) {
        val quadModelId = "quad-model"
        val quadModel = ModelLoader.loadModel(
            "quad-model", "resources/models/quad/quad.obj",
            scene.textureCache
        )
        scene.addModel(quadModel)

        val numRows = NUM_CHUNKS * 2 + 1
        val numCols = numRows
        terrainEntities = Array(numRows) { j ->
            Array(numCols) { i ->
                val entity = Entity("TERRAIN_${j}_$i", quadModelId)
                scene.addEntity(entity)
                entity
            }
        }

        val sceneLights = SceneLights()
        sceneLights.ambientLight.intensity = 0.2f
        scene.sceneLights = sceneLights

        val skyBox = SkyBox("resources/models/skybox/skybox.obj", scene.textureCache)
        skyBox.skyBoxEntity.scale = 50f
        skyBox.skyBoxEntity.updateModelMatrix()
        scene.skyBox = skyBox

        scene.camera.moveUp(0.1f)

        updateTerrain(scene)
    }

    override fun input(window: Window, scene: Scene, diffTimeMillis: Long, inputConsumed: Boolean) {
        val move = diffTimeMillis * MOVEMENT_SPEED
        val camera = scene.camera
        if (window.isKeyPressed(GLFW_KEY_W)) {
            camera.moveForward(move)
        } else if (window.isKeyPressed(GLFW_KEY_S)) {
            camera.moveBackwards(move)
        }
        if (window.isKeyPressed(GLFW_KEY_A)) {
            camera.moveLeft(move)
        } else if (window.isKeyPressed(GLFW_KEY_D)) {
            camera.moveRight(move)
        }

        val mouseInput = window.mouseInput
        if (mouseInput.isRightButtonPressed) {
            val displVec = mouseInput.displVec
            camera.addRotation(
                Math.toRadians((-displVec.x * MOUSE_SENSITIVITY).toDouble()).toFloat(),
                Math.toRadians((-displVec.y * MOUSE_SENSITIVITY).toDouble()).toFloat()
            )
        }
    }

    override fun update(window: Window, scene: Scene, diffTimeMillis: Long) {
        updateTerrain(scene)
    }

    fun updateTerrain(scene: Scene) {
        val cellSize = 10
        val camera = scene.camera
        val cameraPos = camera.position
        val cellCol = (cameraPos.x / cellSize).toInt()
        val cellRow = (cameraPos.z / cellSize).toInt()

        val numRows = NUM_CHUNKS * 2 + 1
        val numCols = numRows
        var zOffset = -NUM_CHUNKS
        val scale = cellSize / 2.0f
        for (j in 0 until numRows) {
            var xOffset = -NUM_CHUNKS
            for (i in 0 until numCols) {
                val entity = terrainEntities[j][i]
                entity.scale = scale
                entity.setPosition((cellCol + xOffset) * 2.0f, 0f, (cellRow + zOffset) * 2.0f)
                entity.modelMatrix.identity().scale(scale).translate(entity.position)
                xOffset++
            }
            zOffset++
        }
    }

    companion object {
        private const val NUM_CHUNKS = 4
    }
}

fun main() {
    ...
    val gameEng = Engine("chapter-12", Window.WindowOptions(), main)
    ...
}
```

[Siguiente capítulo](../chapter-13/chapter-13.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-12) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-12)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
