# Capítulo 17 - Mapas de sombras en cascada

Actualmente somos capaces de representar cómo afecta la luz a los objetos en una escena 3D. Los objetos que reciben más luz se muestran más brillantes que los objetos que no la reciben. Sin embargo, todavía no somos capaces de proyectar sombras. Las sombras aumentarán el grado de realismo de una escena 3D. Esto es lo que haremos en este capítulo.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-17).

## Mapeo de sombras (*Shadow Mapping*)

Utilizaremos una técnica llamada mapeo de sombras (*shadow mapping*), que se usa ampliamente en videojuegos y que no afecta gravemente al rendimiento del motor. El mapeo de sombras puede parecer sencillo de entender, pero es algo difícil de implementar correctamente. O, para ser más precisos, es muy difícil implementarlo de una manera general que cubra todos los casos posibles y produzca resultados consistentes.

Así que empecemos pensando cómo podríamos comprobar si un área específica (en realidad, un fragmento) está en sombra o no. Al dibujar esa área, si podemos lanzar rayos hacia la fuente de luz y alcanzar la fuente de luz sin ninguna colisión, entonces ese píxel está iluminado. Si no, el píxel está en sombra.

La siguiente imagen muestra el caso de una luz puntual: el punto PA puede alcanzar la fuente de luz, pero los puntos PB y PC no pueden, por lo que están en sombra.

![Conceptos de sombras I](assets/shadow_concepts_I.png)

¿Cómo podemos comprobar de manera eficiente si podemos lanzar ese rayo sin colisiones? Una fuente de luz puede emitir teóricamente infinitos rayos de luz, así que ¿cómo comprobamos si un rayo de luz está bloqueado o no? Lo que podemos hacer en lugar de lanzar rayos de luz es mirar la escena 3D desde la perspectiva de la luz y renderizar la escena desde esa ubicación. Podemos situar la cámara en la posición de la luz y renderizar la escena para almacenar la profundidad de cada fragmento. Esto equivale a calcular la distancia de cada fragmento a la fuente de luz. Al final, lo que estamos haciendo es almacenar la distancia mínima vista desde la fuente de luz como un mapa de sombras (*shadow map*).

La siguiente imagen muestra un cubo flotando sobre un plano y una luz perpendicular.

![Conceptos de sombras II](assets/shadow_concepts_II.png)

La escena vista desde la perspectiva de la luz sería algo así (cuanto más oscuro es el color, más cerca está de la fuente de luz).

![Renderizado desde la perspectiva de la luz](assets/render_light_perspective.png)

Con esa información podemos renderizar la escena 3D como de costumbre y comprobar la distancia de cada fragmento a la fuente de luz frente a la distancia mínima almacenada. Si la distancia es menor que el valor almacenado en el mapa de sombras, entonces el objeto está iluminado; de lo contrario, está en sombra. Podemos tener varios objetos que podrían ser alcanzados por el mismo rayo de luz, pero almacenamos la distancia mínima.

Por lo tanto, el mapeo de sombras es un proceso de dos pasos:

* Primero renderizamos la escena desde el espacio de la luz en un mapa de sombras para obtener las distancias mínimas.
* Segundo renderizamos la escena desde el punto de vista de la cámara y usamos ese mapa de profundidad para calcular si los objetos están en sombra o no.

Para renderizar el mapa de profundidad debemos hablar del búfer de profundidad (*depth buffer*). Cuando renderizamos una escena, toda la información de profundidad se almacena en un búfer llamado, obviamente, búfer de profundidad (o *z-buffer*). Esa información de profundidad es el valor $z$ de cada uno de los fragmentos que se renderizan. Si recuerdas de los primeros capítulos, lo que hacemos al renderizar una escena es transformar de coordenadas del mundo a coordenadas de pantalla. Estamos dibujando en un espacio de coordenadas que va de $0$ a $1$ para los ejes $x$ e $y$. Si un objeto está más distante que otro, debemos calcular cómo afecta esto a sus coordenadas $x$ e $y$ a través de la matriz de proyección en perspectiva. Esto no se calcula automáticamente en función del valor $z$, sino que debemos hacerlo nosotros. Lo que realmente se almacena en la coordenada z es la profundidad de ese fragmento, ni más ni menos.

## Mapas de sombras en cascada (*Cascaded Shadow Maps*)

La solución presentada anteriormente, tal como está, no produce resultados de calidad para espacios abiertos. La razón de esto es que la resolución de las sombras está limitada por el tamaño de la textura. Ahora estamos cubriendo un área potencialmente enorme, y las texturas que estamos utilizando para almacenar la información de profundidad no tienen suficiente resolución para obtener buenos resultados. Podrías pensar que la solución es simplemente aumentar la resolución de la textura, pero esto no es suficiente para resolver el problema por completo. Necesitarías texturas enormes para ello. Por lo tanto, una vez explicada la base, explicaremos una técnica llamada Mapas de Sombras en Cascada (*Cascaded Shadow Maps*, CSM), que es una mejora respecto a los mapas de sombras simples.

El concepto clave es que las sombras de los objetos que están más cerca de la cámara necesitan tener una mayor calidad que las sombras de los objetos distantes. Un enfoque podría ser renderizar sombras solo para los objetos cercanos a la cámara, pero esto haría que las sombras aparecieran y desaparecieran a medida que nos movemos por la escena.

El enfoque que utilizan los Mapas de Sombras en Cascada (CSM) consiste en dividir el *frustum* de vista en varias divisiones (*splits*). Las divisiones más cercanas a la cámara cubren una cantidad menor de espacio, mientras que las regiones distantes cubren una región mucho más amplia del espacio. La siguiente figura muestra un *frustum* de vista dividido en tres divisiones.

![Divisiones en cascada](assets/cascade_splits.png)

Para cada una de estas divisiones se renderiza el mapa de profundidad, ajustando las matrices de vista y proyección de la luz para que se ajusten a cada división. De este modo, la textura que almacena el mapa de profundidad cubre un área reducida del *frustum* de vista. Y, dado que la división más cercana a la cámara cubre menos espacio, se incrementa la resolución de profundidad.

Como puede deducirse de la explicación anterior, necesitaremos tantas texturas de profundidad como divisiones, y también cambiaremos las matrices de vista y proyección de la luz para cada una de ellas. Por lo tanto, los pasos a seguir para aplicar CSM son:

* Dividir el *frustum* de vista en n divisiones.
* Mientras se renderiza el mapa de profundidad, para cada división:
  * Calcular las matrices de vista y proyección de la luz.
  * Renderizar la escena desde la perspectiva de la luz en un mapa de profundidad separado.
* Mientras se renderiza la escena:
  * Usar los mapas de profundidad calculados anteriormente.
  * Determinar a qué división pertenece el fragmento que se va a dibujar.
  * Calcular el factor de sombra igual que en los mapas de sombras.

Como puedes ver, el principal inconveniente de los CSM es que necesitamos renderizar la escena, desde la perspectiva de la luz, para cada división. Por eso a menudo solo se utilizan para espacios abiertos (por supuesto, puedes aplicar caché a los cálculos de sombras para reducir la sobrecarga).

## Implementación

La primera clase que crearemos será responsable de calcular las matrices necesarias para renderizar los mapas de sombras desde la perspectiva de la luz. La clase se llama `CascadeShadow` y almacenará la matriz de vista-proyección (desde la perspectiva de la luz) para una división específica de sombra en cascada (atributo `projViewMatrix`) y la distancia del plano lejano para su matriz de proyección ortográfica (atributo `splitDistance`):

```kotlin
class CascadeShadow {

    var projViewMatrix: Matrix4f = Matrix4f()
        private set
    var splitDistance: Float = 0f
        private set
    ...
    companion object {
        const val SHADOW_MAP_CASCADE_COUNT = 3
        ...
    }
}
```

La clase `CascadeShadow` define un método estático (en su `companion object`) llamado `updateCascadeShadows` para inicializar una lista de instancias de sombras en cascada con los valores adecuados. Este método comienza así:

```kotlin
class CascadeShadow {
    ...
    companion object {
        ...
        fun updateCascadeShadows(cascadeShadows: List<CascadeShadow>, scene: Scene) {
            val viewMatrix = scene.camera.viewMatrix
            val projMatrix = scene.projection.projMatrix
            val lightPos = Vector4f(scene.sceneLights.dirLight.direction, 0f)

            val cascadeSplitLambda = 0.95f

            val cascadeSplits = FloatArray(SHADOW_MAP_CASCADE_COUNT)

            val nearClip = projMatrix.perspectiveNear()
            val farClip = projMatrix.perspectiveFar()
            val clipRange = farClip - nearClip

            val minZ = nearClip
            val maxZ = nearClip + clipRange

            val range = maxZ - minZ
            val ratio = maxZ / minZ
            ...
        }
    }
    ...
}
```

Comenzamos obteniendo las matrices que necesitaremos para calcular los datos de las divisiones: las matrices de vista y proyección, la posición de la luz y los planos de recorte cercano y lejano de la proyección en perspectiva que estamos usando para renderizar la escena. Con esa información podemos calcular las distancias de división para cada una de las cascadas de sombras:

```kotlin
class CascadeShadow {
    ...
    companion object {
        ...
        fun updateCascadeShadows(cascadeShadows: List<CascadeShadow>, scene: Scene) {
            ...
            // Calcula las profundidades de división basadas en el frustum de la cámara de vista
            // Basado en el método presentado en https://developer.nvidia.com/gpugems/GPUGems3/gpugems3_ch10.html
            for (i in 0 until SHADOW_MAP_CASCADE_COUNT) {
                val p = (i + 1) / SHADOW_MAP_CASCADE_COUNT.toFloat()
                val log = minZ * ratio.pow(p)
                val uniform = minZ + range * p
                val d = cascadeSplitLambda * (log - uniform) + uniform
                cascadeSplits[i] = (d - nearClip) / clipRange
            }
            ...
        }
    }
    ...
}
```

El algoritmo utilizado para calcular las posiciones de división emplea un esquema logarítmico para distribuir mejor las distancias. Podríamos usar otros enfoques diferentes, como dividir las cascadas de forma uniforme o según una proporción preestablecida. La ventaja del esquema logarítmico es que utiliza menos espacio para las divisiones cercanas a la vista, logrando una mayor resolución para los elementos más próximos a la cámara. Puedes consultar el [artículo de NVIDIA](https://developer.nvidia.com/gpugems/GPUGems3/gpugems3_ch10.html) para ver los detalles matemáticos. El arreglo `cascadeSplits` contendrá un conjunto de valores en el rango \[0, 1] que usaremos más adelante para realizar los cálculos necesarios y obtener las distancias de división y las matrices de proyección de cada cascada.

Ahora definimos un bucle para calcular todos los datos de las divisiones en cascada. En ese bucle, primero creamos las esquinas del *frustum* en el espacio NDC (*Normalized Device Coordinates*, coordenadas normalizadas de dispositivo). Después, proyectamos esas coordenadas al espacio del mundo utilizando la inversa de las matrices de vista y perspectiva. Dado que estamos usando luces direccionales, utilizaremos matrices de proyección ortográfica para renderizar los mapas de sombras; esta es la razón por la que establecemos, como coordenadas NDC, simplemente los límites del cubo que contiene el volumen visible (los objetos distantes no se renderizarán más pequeños, como ocurre en la proyección en perspectiva).

```kotlin
class CascadeShadow {
    ...
    companion object {
        ...
        fun updateCascadeShadows(cascadeShadows: List<CascadeShadow>, scene: Scene) {
            ...
            // Calcula la matriz de proyección ortográfica para cada cascada
            var lastSplitDist = 0.0f
            for (i in 0 until SHADOW_MAP_CASCADE_COUNT) {
                val splitDist = cascadeSplits[i]

                val frustumCorners = arrayOf(
                    Vector3f(-1.0f, 1.0f, -1.0f),
                    Vector3f(1.0f, 1.0f, -1.0f),
                    Vector3f(1.0f, -1.0f, -1.0f),
                    Vector3f(-1.0f, -1.0f, -1.0f),
                    Vector3f(-1.0f, 1.0f, 1.0f),
                    Vector3f(1.0f, 1.0f, 1.0f),
                    Vector3f(1.0f, -1.0f, 1.0f),
                    Vector3f(-1.0f, -1.0f, 1.0f),
                )

                // Proyecta las esquinas del frustum al espacio del mundo
                val invCam = Matrix4f(projMatrix).mul(viewMatrix).invert()
                for (j in 0 until 8) {
                    val invCorner = Vector4f(frustumCorners[j], 1.0f).mul(invCam)
                    frustumCorners[j] = Vector3f(
                        invCorner.x / invCorner.w,
                        invCorner.y / invCorner.w,
                        invCorner.z / invCorner.w
                    )
                }
                ...
            }
            ...
        }
    }
    ...
}
```

En este punto, la variable `frustumCorners` contiene las coordenadas de un cubo que abarca el espacio visible, pero necesitamos las coordenadas del mundo para esta división de cascada específica. Por lo tanto, el siguiente paso es utilizar las distancias de cascada calculadas al inicio del método. Ajustamos las coordenadas de los planos cercano y lejano para esta división específica de acuerdo con las distancias precalculadas:

```kotlin
class CascadeShadow {
    ...
    companion object {
        ...
        fun updateCascadeShadows(cascadeShadows: List<CascadeShadow>, scene: Scene) {
            ...
            for (i in 0 until SHADOW_MAP_CASCADE_COUNT) {
                ...
                for (j in 0 until 4) {
                    val dist = Vector3f(frustumCorners[j + 4]).sub(frustumCorners[j])
                    frustumCorners[j + 4] = Vector3f(frustumCorners[j]).add(Vector3f(dist).mul(splitDist))
                    frustumCorners[j] = Vector3f(frustumCorners[j]).add(Vector3f(dist).mul(lastSplitDist))
                }
                ...
            }
            ...
        }
    }
    ...
}
```

Después de eso, calculamos las coordenadas del centro de esa división (trabajando aún en coordenadas del mundo) y el radio de esa división:

```kotlin
class CascadeShadow {
    ...
    companion object {
        ...
        fun updateCascadeShadows(cascadeShadows: List<CascadeShadow>, scene: Scene) {
            ...
            for (i in 0 until SHADOW_MAP_CASCADE_COUNT) {
                ...
                // Obtiene el centro del frustum
                val frustumCenter = Vector3f(0.0f)
                for (j in 0 until 8) {
                    frustumCenter.add(frustumCorners[j])
                }
                frustumCenter.div(8.0f)

                var radius = 0.0f
                for (j in 0 until 8) {
                    val distance = Vector3f(frustumCorners[j]).sub(frustumCenter).length()
                    radius = max(radius, distance)
                }
                radius = ceil(radius * 16.0f) / 16.0f
                ...
            }
            ...
        }
    }
    ...
}
```

Con esa información, ahora podemos calcular la matriz de vista desde el punto de vista de la luz y la matriz de proyección ortográfica, así como la distancia de división (en coordenadas de vista de la cámara):

```kotlin
class CascadeShadow {
    ...
    companion object {
        ...
        fun updateCascadeShadows(cascadeShadows: List<CascadeShadow>, scene: Scene) {
            ...
            for (i in 0 until SHADOW_MAP_CASCADE_COUNT) {
                ...
                val maxExtents = Vector3f(radius)
                val minExtents = Vector3f(maxExtents).mul(-1f)

                val lightDir = Vector3f(lightPos.x, lightPos.y, lightPos.z).mul(-1f).normalize()
                val eye = Vector3f(frustumCenter).sub(Vector3f(lightDir).mul(-minExtents.z))
                val up = Vector3f(0.0f, 1.0f, 0.0f)
                val lightViewMatrix = Matrix4f().lookAt(eye, frustumCenter, up)
                val lightOrthoMatrix = Matrix4f().ortho(
                    minExtents.x, maxExtents.x, minExtents.y, maxExtents.y, 0.0f, maxExtents.z - minExtents.z, true
                )

                // Almacena la distancia de división y la matriz en la cascada
                val cascadeShadow = cascadeShadows[i]
                cascadeShadow.splitDistance = (nearClip + splitDist * clipRange) * -1.0f
                cascadeShadow.projViewMatrix = lightOrthoMatrix.mul(lightViewMatrix)

                lastSplitDist = cascadeSplits[i]
            }
            ...
        }
    }
    ...
}
```

Ya hemos completado el código que calcula las matrices necesarias para renderizar los mapas de sombras. Por lo tanto, podemos empezar a programar las clases necesarias para realizar ese renderizado. En este caso, renderizaremos a una imagen diferente (una imagen de profundidad). Necesitaremos una textura por cada división del mapa de cascada. Para gestionar esto, crearemos una nueva clase llamada `ArrTexture` que creará un conjunto de texturas y se define así:

```kotlin
package org.lwjglb.engine.graph

import org.lwjgl.opengl.GL11.*
import org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE
import org.lwjgl.opengl.GL14.GL_TEXTURE_COMPARE_MODE
import java.nio.ByteBuffer

class ArrTexture(numTextures: Int, width: Int, height: Int, pixelFormat: Int) {

    val ids: IntArray = IntArray(numTextures)

    init {
        glGenTextures(ids)

        for (i in 0 until numTextures) {
            glBindTexture(GL_TEXTURE_2D, ids[i])
            glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT, width, height, 0, pixelFormat, GL_FLOAT, null as ByteBuffer?)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_NONE)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        }
    }

    fun cleanup() {
        for (id in ids) {
            glDeleteTextures(id)
        }
    }
}
```

Establecemos el modo de envoltura (*wrapping*) de la textura en `GL_CLAMP_TO_EDGE`, ya que no queremos que la textura se repita en caso de que excedamos el rango $[0, 1]$.

Ahora que ya somos capaces de crear texturas vacías, necesitamos poder renderizar una escena en ellas. Para lograrlo debemos usar *Frame Buffer Objects* (u FBO). Un *Frame Buffer* es una colección de búferes que puede usarse como destino para el renderizado. Cuando hemos estado renderizando en pantalla, hemos estado usando el búfer predeterminado de OpenGL. OpenGL nos permite renderizar en búferes definidos por el usuario mediante FBOs. Aislaremos el resto del código del proceso de creación de FBOs para el mapeo de sombras creando una nueva clase llamada `ShadowBuffer`. Esta es la definición de dicha clase:

```kotlin
package org.lwjglb.engine.graph

import org.lwjgl.opengl.GL11.*
import org.lwjgl.opengl.GL13.glActiveTexture
import org.lwjgl.opengl.GL30.*

class ShadowBuffer {

    val depthMapTexture: ArrTexture
    val depthMapFBO: Int

    init {
        // Crea un FBO para renderizar el mapa de profundidad
        depthMapFBO = glGenFramebuffers()

        // Crea las texturas del mapa de profundidad
        depthMapTexture = ArrTexture(
            CascadeShadow.SHADOW_MAP_CASCADE_COUNT,
            SHADOW_MAP_WIDTH,
            SHADOW_MAP_HEIGHT,
            GL_DEPTH_COMPONENT
        )

        // Adjunta la textura del mapa de profundidad al FBO
        glBindFramebuffer(GL_FRAMEBUFFER, depthMapFBO)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depthMapTexture.ids[0], 0)

        // Establece solo profundidad
        glDrawBuffer(GL_NONE)
        glReadBuffer(GL_NONE)

        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw RuntimeException("No se pudo crear el FrameBuffer")
        }

        // Desvincula
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
    }

    fun bindTextures(start: Int) {
        for (i in 0 until CascadeShadow.SHADOW_MAP_CASCADE_COUNT) {
            glActiveTexture(start + i)
            glBindTexture(GL_TEXTURE_2D, depthMapTexture.ids[i])
        }
    }

    fun cleanup() {
        glDeleteFramebuffers(depthMapFBO)
        depthMapTexture.cleanup()
    }

    companion object {
        const val SHADOW_MAP_WIDTH = 4096
        const val SHADOW_MAP_HEIGHT = SHADOW_MAP_WIDTH
    }
}
```

La clase `ShadowBuffer` define dos constantes que determinan el tamaño de la textura que contendrá el mapa de profundidad. También define dos atributos: uno para el FBO y otro para la textura. En el bloque de inicialización (`init`), creamos un nuevo FBO y un arreglo de texturas. Cada elemento de ese arreglo se utilizará para renderizar un mapa de sombras para cada división de sombra en cascada. Para el FBO usaremos como formato de píxel la constante `GL_DEPTH_COMPONENT`, ya que solo nos interesa almacenar valores de profundidad. Luego adjuntamos el FBO a la instancia de textura.

Las siguientes líneas establecen explícitamente que el FBO no renderice ningún color. Un FBO necesita un búfer de color, pero no vamos a necesitarlo. Por eso configuramos los búferes de color a usar como `GL_NONE`.

Ahora podemos poner a trabajar todas las clases anteriores para renderizar los mapas de sombras. Haremos esto en una nueva clase llamada `ShadowRender`, que comienza así:

```kotlin
package org.lwjglb.engine.graph

import org.lwjgl.opengl.GL30.*
import org.lwjglb.engine.scene.*

class ShadowRender {
    val cascadeShadows: List<CascadeShadow>
    private val shaderProgram: ShaderProgram
    val shadowBuffer: ShadowBuffer
    private lateinit var uniformsMap: UniformsMap

    init {
        val shaderModuleDataList = listOf(
            ShaderProgram.ShaderModuleData("resources/shaders/shadow.vert", GL_VERTEX_SHADER)
        )
        shaderProgram = ShaderProgram(shaderModuleDataList)

        shadowBuffer = ShadowBuffer()

        cascadeShadows = List(CascadeShadow.SHADOW_MAP_CASCADE_COUNT) { CascadeShadow() }

        createUniforms()
    }

    fun cleanup() {
        shaderProgram.cleanup()
        shadowBuffer.cleanup()
    }

    private fun createUniforms() {
        uniformsMap = UniformsMap(shaderProgram.programId)
        uniformsMap.createUniform("modelMatrix")
        uniformsMap.createUniform("projViewMatrix")
        uniformsMap.createUniform("bonesMatrices")
    }
    ...
}
```

Como puedes ver, es bastante similar a las otras clases de renderizado: creamos el programa de shaders, los *uniforms* necesarios y proporcionamos un método `cleanup`. Las únicas excepciones son:

* Solo nos interesan los valores de profundidad, así que no necesitamos un *fragment shader* en absoluto; simplemente volcamos la posición del vértice, incluida su profundidad, desde un *vertex shader*.
* Creamos las divisiones de sombras en cascada (modeladas mediante instancias de la clase `CascadeShadow`). Además de eso, exponemos propiedades para obtener los mapas de sombras en cascada y el búfer donde renderizamos dichos mapas de sombras. Estas propiedades se usarán en la clase `SceneRender` para acceder a los datos de los mapas de sombras.

El método `render` en la clase `ShadowRender` se define así:

```kotlin
class ShadowRender {
    ...
    fun render(scene: Scene) {
        CascadeShadow.updateCascadeShadows(cascadeShadows, scene)

        glBindFramebuffer(GL_FRAMEBUFFER, shadowBuffer.depthMapFBO)
        glViewport(0, 0, ShadowBuffer.SHADOW_MAP_WIDTH, ShadowBuffer.SHADOW_MAP_HEIGHT)

        shaderProgram.bind()

        val models = scene.modelMap.values
        for (i in 0 until CascadeShadow.SHADOW_MAP_CASCADE_COUNT) {
            glFramebufferTexture2D(
                GL_FRAMEBUFFER,
                GL_DEPTH_ATTACHMENT,
                GL_TEXTURE_2D,
                shadowBuffer.depthMapTexture.ids[i],
                0
            )
            glClear(GL_DEPTH_BUFFER_BIT)

            val shadowCascade = cascadeShadows[i]
            uniformsMap.setUniform("projViewMatrix", shadowCascade.projViewMatrix)

            for (model in models) {
                val entities = model.entitiesList
                for (material in model.materialList) {
                    for (mesh in material.meshList) {
                        glBindVertexArray(mesh.vaoId)
                        for (entity in entities) {
                            uniformsMap.setUniform("modelMatrix", entity.modelMatrix)
                            val animationData = entity.animationData
                            if (animationData == null) {
                                uniformsMap.setUniform("bonesMatrices", AnimationData.DEFAULT_BONES_MATRICES)
                            } else {
                                uniformsMap.setUniform("bonesMatrices", animationData.currentFrame.boneMatrices())
                            }
                            glDrawElements(GL_TRIANGLES, mesh.numVertices, GL_UNSIGNED_INT, 0)
                        }
                    }
                }
            }
        }

        shaderProgram.unbind()
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
    }
}
```

Lo primero que hacemos es actualizar los mapas de cascada, es decir, las matrices de proyección de cada división en cascada para poder renderizar los mapas de sombras (la escena puede actualizarse, la cámara moverse, el jugador o las animaciones). Esto es algo que tal vez quieras almacenar en caché y recalcular solo si la escena ha cambiado. Para simplificar, lo hacemos en cada fotograma. Después de eso, vinculamos el *frame buffer* donde renderizaremos los mapas de sombras llamando a la función `glBindFramebuffer`. Lo limpiamos e iteramos sobre las diferentes divisiones de sombras en cascada.

Para cada división realizamos las siguientes acciones:

* Vincular la textura asociada a una división de sombra en cascada llamando a `glFramebufferTexture2D` y limpiarla.
* Actualizar la matriz de proyección según la división de sombra en cascada actual.
* Renderizar cada entidad tal como solíamos hacer en la clase `SceneRender`.

Necesitamos un nuevo *vertex shader* (`shadow.vert`), que se define así:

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

uniform mat4 modelMatrix;
uniform mat4 projViewMatrix;
uniform mat4 bonesMatrices[MAX_BONES];

void main()
{
    vec4 initPos = vec4(0, 0, 0, 0);
    int count = 0;
    for (int i = 0; i < MAX_WEIGHTS; i++) {
        float weight = boneWeights[i];
        if (weight > 0) {
            count++;
            int boneIndex = boneIndices[i];
            vec4 tmpPos = bonesMatrices[boneIndex] * vec4(position, 1.0);
            initPos += weight * tmpPos;
        }
    }
    if (count == 0) {
        initPos = vec4(position, 1.0);
    }

    gl_Position = projViewMatrix * modelMatrix * initPos;
}
```

Como puedes ver, recibimos el mismo conjunto de atributos de entrada que en el *vertex shader* de la escena; simplemente proyectamos la posición, actualizando previamente la posición de entrada según las matrices del modelo y los datos de animación.

Ahora necesitamos actualizar la clase `SceneRender` para usar los mapas de sombras en cascada al renderizar y así mostrar las sombras correctamente. Primero, accederemos a los mapas de sombras como texturas en el *fragment shader*; por lo tanto, debemos crear *uniforms* para ellos. También necesitamos pasar las matrices de proyección de las divisiones en cascada y la distancia de división para seleccionar qué división debe usarse según la posición del vértice.

```kotlin
class SceneRender {
    ...
    private fun createUniforms() {
        ...
        for (i in 0 until CascadeShadow.SHADOW_MAP_CASCADE_COUNT) {
            uniformsMap.createUniform("shadowMap[$i]")
            uniformsMap.createUniform("cascadeshadows[$i].projViewMatrix")
            uniformsMap.createUniform("cascadeshadows[$i].splitDistance")
        }
    }
    ...
}
```

En el método `render` de la clase `SceneRender` solo necesitamos rellenar esos *uniforms* antes de renderizar los modelos:

```kotlin
class SceneRender {
    ...
    fun render(scene: Scene, shadowRender: ShadowRender) {
        ...
        uniformsMap.setUniform("txtSampler", 0)
        uniformsMap.setUniform("normalSampler", 1)

        val start = 2
        val cascadeShadows = shadowRender.cascadeShadows
        for (i in 0 until CascadeShadow.SHADOW_MAP_CASCADE_COUNT) {
            uniformsMap.setUniform("shadowMap[$i]", start + i)
            val cascadeShadow = cascadeShadows[i]
            uniformsMap.setUniform("cascadeshadows[$i].projViewMatrix", cascadeShadow.projViewMatrix)
            uniformsMap.setUniform("cascadeshadows[$i].splitDistance", cascadeShadow.splitDistance)
        }

        shadowRender.shadowBuffer.bindTextures(GL_TEXTURE2)
        ...
    }
    ...
}
```

Ahora veamos los cambios en los shaders de la escena. En el *vertex shader* (`scene.vert`), simplemente necesitaremos pasar al *fragment shader* también la posición del vértice en coordenadas del modelo (sin verse afectada por la matriz de vista):

```glsl
#version 330
...
out vec3 outNormal;
out vec3 outTangent;
out vec3 outBitangent;
out vec2 outTextCoord;
out vec3 outViewPosition;
out vec4 outWorldPosition;
...
void main()
{
    ...
    outViewPosition  = mvPosition.xyz;
    outWorldPosition = modelMatrix * initPos;
    ...
}
```

La mayoría de los cambios estarán en el *fragment shader* (`scene.frag`):

```glsl
#version 330
...
const int DEBUG_SHADOWS = 0;
...
const float BIAS = 0.0005;
const float SHADOW_FACTOR = 0.25;
...
in vec3 outViewPosition;
in vec4 outWorldPosition;
```

Primero definimos un conjunto de constantes:

* `DEBUG_SHADOWS`: Controlará si aplicamos un color a los fragmentos para identificar la división en cascada a la que se asignarán (deberá tener el valor `1` para activarlo).
* `SHADOW_FACTOR`: El factor de oscurecimiento que se aplicará a un fragmento cuando esté en sombra.
* `BIAS`: El sesgo de profundidad (*depth bias*) que se aplica al estimar si un fragmento está afectado por una sombra o no. Esto se utiliza para reducir artefactos en las sombras, como el *shadow acne* (acné de sombras). El *shadow acne* se produce por la resolución limitada de la textura que almacena el mapa de profundidad, lo que genera artefactos extraños. Resolveremos este problema estableciendo un umbral que reducirá los problemas de precisión.

Después de eso, definimos los nuevos *uniforms* que almacenan las divisiones en cascada y las texturas de los mapas de sombras. También necesitaremos pasar al shader la matriz de vista inversa. En el capítulo anterior, usamos la inversa de la matriz de proyección para obtener la posición del fragmento en coordenadas de vista. En este caso, necesitamos ir un paso más allá y obtener también la posición del fragmento en coordenadas del mundo; si multiplicamos la matriz de vista inversa por la posición del fragmento en coordenadas de vista, obtendremos las coordenadas del mundo. Además de eso, necesitamos las matrices de vista-proyección de las divisiones en cascada, así como sus distancias de división. También necesitamos un arreglo de *uniforms* con la información de la cascada y un arreglo de *samplers* para acceder, como un arreglo de texturas, a los resultados del proceso de renderizado de sombras. En lugar de un arreglo de *samplers*, podrías usar un `sampler2DArray` (con un arreglo de *samplers*, como el que se usa aquí, podrías hacer que cada textura de cascada del mapa de sombras tenga un tamaño diferente. Por lo tanto, ofrece un poco más de flexibilidad, aunque aquí no la estemos aprovechando).

```glsl
...
struct CascadeShadow {
    mat4 projViewMatrix;
    float splitDistance;
};
...
uniform CascadeShadow cascadeshadows[NUM_CASCADES];
uniform sampler2D shadowMap[NUM_CASCADES];
...
```

Crearemos una nueva función llamada `calcShadow` que, dada una posición en el mundo y un índice de división en cascada, devolverá un factor de sombra que se aplicará al color final del fragmento. Si el fragmento no se ve afectado por una sombra, el resultado será `1`, por lo que no afectará al color final:

```glsl
...
float calcShadow(vec4 worldPosition, int idx) {
    vec4 shadowMapPosition = cascadeshadows[idx].projViewMatrix * worldPosition;
    float shadow = 1.0;
    vec4 shadowCoord = (shadowMapPosition / shadowMapPosition.w) * 0.5 + 0.5;
    shadow = textureProj(shadowCoord, vec2(0, 0), idx);
    return shadow;
}
...
```

Esta función transforma desde el espacio de coordenadas del mundo al espacio NDC de la luz direccional, para una división en cascada específica, usando su proyección ortográfica. Es decir, multiplicamos el espacio del mundo por la matriz de vista-proyección de la división en cascada especificada. Después, necesitamos transformar esas coordenadas a coordenadas de textura (es decir, en el rango \[0, 1], comenzando en la esquina superior izquierda). Con esa información, usaremos la función `textureProj`, que simplemente selecciona la textura del mapa de sombras adecuada y, dependiendo del valor resultante, aplicará el factor de sombra:

```glsl
...
float textureProj(vec4 shadowCoord, vec2 offset, int idx) {
    float shadow = 1.0;

    if (shadowCoord.z > -1.0 && shadowCoord.z < 1.0) {
        float dist = 0.0;
        dist = texture(shadowMap[idx], vec2(shadowCoord.xy + offset)).r;
        if (shadowCoord.w > 0 && dist < shadowCoord.z - BIAS) {
            shadow = SHADOW_FACTOR;
        }
    }
    return shadow;
}
...
```

En la función `main`, tomando como entrada la posición en vista, iteramos sobre las distancias de división calculadas para cada división en cascada, con el fin de determinar el índice de cascada al que pertenece este fragmento y calcular el factor de sombra:

```glsl
...
void main() {
    ...
    ...
    vec4 diffuseSpecularComp = calcDirLight(diffuse, specular, dirLight, outViewPosition, normal);

    int cascadeIndex = 0;
    for (int i=0; i<NUM_CASCADES - 1; i++) {
        if (outViewPosition.z < cascadeshadows[i].splitDistance) {
            cascadeIndex = i + 1;
        }
    }
    float shadowFactor = calcShadow(outWorldPosition, cascadeIndex);

    for (int i=0; i<MAX_POINT_LIGHTS; i++) {
        if (pointLights[i].intensity > 0) {
            diffuseSpecularComp += calcPointLight(diffuse, specular, pointLights[i], outViewPosition, normal);
        }
    }

    for (int i=0; i<MAX_SPOT_LIGHTS; i++) {
        if (spotLights[i].pl.intensity > 0) {
            diffuseSpecularComp += calcSpotLight(diffuse, specular, spotLights[i], outViewPosition, normal);
        }
    }
    fragColor = ambient + diffuseSpecularComp;
    fragColor.rgb = fragColor.rgb * shadowFactor;

    if (fog.activeFog == 1) {
        fragColor = calcFog(outViewPosition, fragColor, fog, ambientLight.color, dirLight);
    }

    if (DEBUG_SHADOWS == 1) {
        switch (cascadeIndex) {
            case 0:
            fragColor.rgb *= vec3(1.0f, 0.25f, 0.25f);
            break;
            case 1:
            fragColor.rgb *= vec3(0.25f, 1.0f, 0.25f);
            break;
            case 2:
            fragColor.rgb *= vec3(0.25f, 0.25f, 1.0f);
            break;
            default :
            fragColor.rgb *= vec3(1.0f, 1.0f, 0.25f);
            break;
        }
    }
}
```

El color final del fragmento se modula por el factor de sombra. Finalmente, si el modo de depuración está activado, aplicamos un color a ese fragmento para identificar las cascadas que estamos utilizando.

Por último, necesitamos actualizar la clase `Render` para instanciar y utilizar la clase `ShadowRender`. También moveremos el código de activación del *blending* a esta clase:

```kotlin
class Render(window: Window) {
    ...
    private val shadowRender: ShadowRender

    init {
        ...
        // Soporte para transparencias
        glEnable(GL_BLEND)
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
        ...
        shadowRender = ShadowRender()
    }

    fun cleanup() {
        ...
        shadowRender.cleanup()
    }

    fun render(window: Window, scene: Scene) {
        shadowRender.render(scene)
        ...
        sceneRender.render(scene, shadowRender)
        ...
    }
    ...
}
```

En la clase `Main`, simplemente eliminamos el código de sonido. Al final podrás ver algo como esto:

![Resultado de las sombras](assets/result_shadows.png)

Si estableces la constante `DEBUG_SHADOWS` en `1`, verás cómo se dividen las sombras en cascada:

![Resultado de depuración de las sombras](assets/result_shadows_debug.png)

[Siguiente capítulo](../chapter-18/chapter-18.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-17) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-17)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
