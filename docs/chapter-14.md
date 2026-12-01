# Capítulo 14 - Mapeado de normales (Normal Mapping)

En este capítulo explicaremos una técnica que mejorará drásticamente el aspecto de nuestros modelos 3D. Hasta ahora somos capaces de aplicar texturas a modelos 3D complejos, pero nuestros modelos aún están lejos de parecerse a objetos reales. Las superficies en el mundo real no son perfectamente planas; tienen imperfecciones de las que nuestros modelos 3D carecen actualmente.

Para renderizar escenas más realistas, utilizaremos mapas de normales (normal maps). Si observas una superficie plana en el mundo real, notarás que esas imperfecciones son visibles incluso a distancia debido a la forma en que la luz se refleja en ella. En una escena 3D, una superficie plana no tiene imperfecciones, por lo que incluso si le aplicamos una textura, la forma en que la luz se refleja en la superficie no cambiará, haciendo que parezca plana y poco realista.

Podríamos pensar en aumentar el detalle de nuestros modelos incrementando el número de triángulos para reflejar esas imperfecciones, pero el rendimiento se degradaría. Para aumentar el realismo, debemos aplicar un sistema que cambie la forma en que la luz se refleja en las superficies. Esto se logra con la técnica de mapeado de normales (normal mapping).

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-14).

## Conceptos

Volvamos al ejemplo de la superficie plana. Un plano puede definirse mediante dos triángulos que forman un cuadrilátero (quad). Si recuerdas de los capítulos de iluminación, el elemento que modela cómo se refleja la luz son las normales de la superficie. En este caso, tenemos una única normal para toda la superficie; cada fragmento de la superficie utiliza la misma normal al calcular cómo le afecta la luz. Esto se muestra en la siguiente figura.

![Normales de la superficie](assets/surface_normals.png)

Si pudiéramos cambiar las normales para cada fragmento de la superficie, podríamos modelar las imperfecciones de la superficie para renderizarlas de una forma más realista. Esto se muestra en la siguiente figura.

![Normales de los fragmentos](assets/fragment_normals.png)

La forma en que vamos a lograr esto es cargando otra textura que almacena las normales de la superficie. Cada píxel de la textura de normales contendrá los valores de las coordenadas $x$, $y$ y $z$ de la normal almacenados como un valor RGB.

Usemos la siguiente textura para dibujar un cuadrilátero.

![Textura](assets/rock.png)

Un ejemplo de textura de mapa de normales para la imagen anterior puede ser el siguiente.

![Textura de mapa de normales](assets/rock_normals.png)

Como puedes ver, es como si hubiéramos aplicado una transformación de color a la textura original. Cada píxel almacena información de la normal usando componentes de color. Algo que normalmente verás al observar mapas de normales es que los colores dominantes tienden hacia el azul. Esto se debe al hecho de que las normales apuntan hacia el eje $z$ positivo. La componente $z$ normalmente tendrá un valor mucho mayor que las componentes $x$ e $y$ en superficies planas, ya que la normal apunta hacia fuera de la superficie. Como las coordenadas $x$, $y$, $z$ se mapean a RGB, la componente azul también tendrá un valor más alto.

Por lo tanto, para renderizar un objeto usando mapas de normales solo necesitamos una textura adicional y utilizarla al renderizar los fragmentos para obtener el valor de normal apropiado.

## Implementación

Por lo general, los mapas de normales no se definen de esa manera; suelen definirse en el llamado espacio tangente (tangent space). El espacio tangente es un sistema de coordenadas local a cada triángulo del modelo. En ese espacio de coordenadas, el eje $z$ siempre apunta hacia fuera de la superficie. Esta es la razón por la que un mapa de normales suele ser azulado, incluso en modelos complejos con caras opuestas. Para manejar el espacio tangente, necesitamos los vectores normal, tangente y bitangente. Ya tenemos el vector normal; los vectores tangente y bitangente son vectores perpendiculares al vector normal. Necesitamos estos vectores para calcular la matriz `TBN`, que nos permitirá transformar los datos que están en espacio tangente al sistema de coordenadas que estamos usando en nuestros shaders.

Puedes consultar un excelente tutorial sobre este aspecto [aquí](https://learnopengl.com/Advanced-Lighting/Normal-Mapping).

Por lo tanto, el primer paso es añadir soporte para la carga del mapeado de normales en la clase `ModelLoader`, incluyendo la información de tangente y bitangente. Si recuerdas, al configurar las banderas de carga de modelos para assimp, incluimos esta: `aiProcess_CalcTangentSpace`. Esta bandera permite calcular automáticamente los datos de tangente y bitangente.

En el método `processMaterial`, primero consultaremos la presencia de una textura de mapa de normales. Si está presente, cargamos esa textura y asociamos su ruta al material:

```kotlin
class ModelLoader {
    ...
    companion object {
        ...
        private fun processMaterial(
            aiMaterial: AIMaterial,
            modelDir: String,
            textureCache: TextureCache
        ): Material {
            ...
            MemoryStack.stackPush().use { stack ->
                ...
                val aiNormalMapPath = AIString.calloc(stack)
                Assimp.aiGetMaterialTexture(
                    aiMaterial, aiTextureType_NORMALS, 0, aiNormalMapPath, null as IntBuffer?,
                    null, null, null, null, null
                )
                val normalMapPath = aiNormalMapPath.dataString()
                if (normalMapPath.isNotEmpty()) {
                    val fullPath = "$modelDir${File.separator}${File(normalMapPath).name}"
                    material.normalMapPath = fullPath
                    textureCache.createTexture(fullPath)
                }
                return material
            }
        }
        ...
    }
}
```

En el método `processMesh` también necesitamos cargar los datos de tangentes y bitangentes:

```kotlin
class ModelLoader {
    ...
    companion object {
        ...
        private fun processMesh(aiMesh: AIMesh): Mesh {
            ...
            val tangents = processTangents(aiMesh, normals)
            val bitangents = processBitangents(aiMesh, normals)
            ...
            return Mesh(vertices, normals, tangents, bitangents, textCoords, indices)
        }
        ...
    }
}
```

Los métodos `processTangents` y `processBitangents` son bastante similares al que carga las normales:

```kotlin
class ModelLoader {
    ...
    companion object {
        ...
        private fun processBitangents(aiMesh: AIMesh, normals: FloatArray): FloatArray {
            val buffer = aiMesh.mBitangents()
            var data = FloatArray((buffer?.remaining() ?: 0) * 3)
            var pos = 0
            while (buffer != null && buffer.remaining() > 0) {
                val aiBitangent = buffer.get()
                data[pos++] = aiBitangent.x()
                data[pos++] = aiBitangent.y()
                data[pos++] = aiBitangent.z()
            }

            // Assimp podría no calcular tangentes en modelos sin coordenadas de textura. Simplemente creamos valores vacíos
            if (data.isEmpty()) {
                data = FloatArray(normals.size)
            }
            return data
        }
        ...
        private fun processTangents(aiMesh: AIMesh, normals: FloatArray): FloatArray {
            val buffer = aiMesh.mTangents()
            var data = FloatArray((buffer?.remaining() ?: 0) * 3)
            var pos = 0
            while (buffer != null && buffer.remaining() > 0) {
                val aiTangent = buffer.get()
                data[pos++] = aiTangent.x()
                data[pos++] = aiTangent.y()
                data[pos++] = aiTangent.z()
            }

            // Assimp podría no calcular tangentes en modelos sin coordenadas de textura. Simplemente creamos valores vacíos
            if (data.isEmpty()) {
                data = FloatArray(normals.size)
            }
            return data
        }
        ...
    }
}
```

Como puedes ver, también debemos modificar las clases `Mesh` y `Material` para almacenar los nuevos datos. Empecemos con la clase `Mesh`:

```kotlin
class Mesh(
    positions: FloatArray,
    normals: FloatArray,
    tangents: FloatArray,
    bitangents: FloatArray,
    textCoords: FloatArray,
    indices: IntArray
) {
    ...
    init {
        ...
        // VBO de tangentes
        vboId = glGenBuffers()
        vboIdList.add(vboId)
        val tangentsBuffer = MemoryUtil.memCallocFloat(tangents.size)
        tangentsBuffer.put(0, tangents)
        glBindBuffer(GL_ARRAY_BUFFER, vboId)
        glBufferData(GL_ARRAY_BUFFER, tangentsBuffer, GL_STATIC_DRAW)
        glEnableVertexAttribArray(2)
        glVertexAttribPointer(2, 3, GL_FLOAT, false, 0, 0)

        // VBO de bitangentes
        vboId = glGenBuffers()
        vboIdList.add(vboId)
        val bitangentsBuffer = MemoryUtil.memCallocFloat(bitangents.size)
        bitangentsBuffer.put(0, bitangents)
        glBindBuffer(GL_ARRAY_BUFFER, vboId)
        glBufferData(GL_ARRAY_BUFFER, bitangentsBuffer, GL_STATIC_DRAW)
        glEnableVertexAttribArray(3)
        glVertexAttribPointer(3, 3, GL_FLOAT, false, 0, 0)

        // VBO de coordenadas de textura
        ...
        glEnableVertexAttribArray(4)
        glVertexAttribPointer(4, 2, GL_FLOAT, false, 0, 0)
        ...
        MemoryUtil.memFree(tangentsBuffer)
        MemoryUtil.memFree(bitangentsBuffer)
        ...
    }
    ...
}
```

Necesitamos crear dos nuevos VBO para los datos de tangente y bitangente (que siguen una estructura similar a los datos de normales) y, por lo tanto, actualizar la posición del VBO de coordenadas de textura.

En la clase `Material` debemos incluir la ruta a la textura del mapa de normales:

```kotlin
class Material {
    ...
    var normalMapPath: String? = null
    ...
}
```

Ahora debemos modificar los shaders, empezando por el vertex shader de la escena (`scene.vert`):

```glsl
#version 330

layout (location=0) in vec3 position;
layout (location=1) in vec3 normal;
layout (location=2) in vec3 tangent;
layout (location=3) in vec3 bitangent;
layout (location=4) in vec2 texCoord;

out vec3 outPosition;
out vec3 outNormal;
out vec3 outTangent;
out vec3 outBitangent;
out vec2 outTextCoord;

uniform mat4 projectionMatrix;
uniform mat4 viewMatrix;
uniform mat4 modelMatrix;

void main()
{
    mat4 modelViewMatrix = viewMatrix * modelMatrix;
    vec4 mvPosition =  modelViewMatrix * vec4(position, 1.0);
    gl_Position   = projectionMatrix * mvPosition;
    outPosition   = mvPosition.xyz;
    outNormal     = normalize(modelViewMatrix * vec4(normal, 0.0)).xyz;
    outTangent    = normalize(modelViewMatrix * vec4(tangent, 0)).xyz;
    outBitangent  = normalize(modelViewMatrix * vec4(bitangent, 0)).xyz;
    outTextCoord  = texCoord;
}
```
Como puedes ver, debemos definir los nuevos datos de entrada asociados a la bitangente y la tangente. Transformamos esos elementos de la misma forma en que manejamos la normal: pasando esos datos como entrada al fragment shader (`scene.frag`):

```glsl
#version 330
...
in vec3 outTangent;
in vec3 outBitangent;
...
struct Material
{
    vec4 ambient;
    vec4 diffuse;
    vec4 specular;
    float reflectance;
    int hasNormalMap;
};
...
uniform sampler2D normalSampler;
...
```

Comenzamos definiendo las nuevas entradas desde el vertex shader, incluyendo un elemento adicional para la estructura `Material` que indica si hay un mapa de normales disponible o no (`hasNormalMap`). También añadimos un nuevo uniform para la textura del mapa de normales (`normalSampler`). El siguiente paso es definir una función que actualice la normal basándose en la textura del mapa de normales:

```glsl
...
...
vec3 calcNormal(vec3 normal, vec3 tangent, vec3 bitangent, vec2 textCoords) {
    mat3 TBN = mat3(tangent, bitangent, normal);
    vec3 newNormal = texture(normalSampler, textCoords).rgb;
    newNormal = normalize(newNormal * 2.0 - 1.0);
    newNormal = normalize(TBN * newNormal);
    return newNormal;
}

void main() {
    vec4 text_color = texture(txtSampler, outTextCoord);
    vec4 ambient = calcAmbient(ambientLight, text_color + material.ambient);
    vec4 diffuse = text_color + material.diffuse;
    vec4 specular = text_color + material.specular;

    vec3 normal = outNormal;
    if (material.hasNormalMap > 0) {
        normal = calcNormal(outNormal, outTangent, outBitangent, outTextCoord);
    }

    vec4 diffuseSpecularComp = calcDirLight(diffuse, specular, dirLight, outPosition, normal);

    for (int i=0; i<MAX_POINT_LIGHTS; i++) {
        if (pointLights[i].intensity > 0) {
            diffuseSpecularComp += calcPointLight(diffuse, specular, pointLights[i], outPosition, normal);
        }
    }

    for (int i=0; i<MAX_SPOT_LIGHTS; i++) {
        if (spotLights[i].pl.intensity > 0) {
            diffuseSpecularComp += calcSpotLight(diffuse, specular, spotLights[i], outPosition, normal);
        }
    }
    fragColor = ambient + diffuseSpecularComp;

    if (fog.activeFog == 1) {
        fragColor = calcFog(outPosition, fragColor, fog, ambientLight.color, dirLight);
    }
}
```

La función `calcNormal` recibe los siguientes parámetros:

* La normal del vértice.
* La tangente del vértice.
* La bitangente del vértice.
* Las coordenadas de textura.

Lo primero que hacemos en esa función es calcular la matriz TBN. Después, obtenemos el valor de la normal desde la textura del mapa de normales y usamos la matriz TBN para pasar del espacio tangente al espacio de vista (view space). Recuerda que el color que obtenemos corresponde a las coordenadas de la normal, pero como están almacenadas como valores RGB se encuentran en el rango [0, 1]. Necesitamos transformarlas para que estén en el rango [-1, 1], así que simplemente multiplicamos por dos y restamos 1.

Finalmente, usamos esa función solo si el material define una textura de mapa de normales.

También debemos modificar la clase `SceneRender` para crear y usar las nuevas normales que empleamos en los shaders:

```kotlin
class SceneRender {
    ...
    private fun createUniforms() {
        ...
        uniformsMap.createUniform("normalSampler")
        ...
        uniformsMap.createUniform("material.hasNormalMap")
        ...
    }

    fun render(scene: Scene) {
        ...
        uniformsMap.setUniform("normalSampler", 1)
        ...
        for (model in models) {
            ...
            for (material in model.materialList) {
                ...
                val normalMapPath = material.normalMapPath
                val hasNormalMapPath = normalMapPath != null
                uniformsMap.setUniform("material.hasNormalMap", if (hasNormalMapPath) 1 else 0)
                ...
                if (normalMapPath != null) {
                    val normalMapTexture = textureCache.getTexture(normalMapPath)
                    glActiveTexture(GL_TEXTURE1)
                    normalMapTexture.bind()
                }
                ...
            }
        }
        ...
    }
    ...
}
```

Necesitamos actualizar el vertex shader de la skybox porque ahora tenemos nuevos vectores entre los datos de la normal y la coordenada de textura:

```glsl
#version 330

layout (location=0) in vec3 position;
layout (location=1) in vec3 normal;
layout (location=4) in vec2 texCoord;
...
```

El último paso es actualizar la clase `Main` para mostrar este efecto. Cargaremos dos cuadriláteros, uno con mapa de normales asociado y otro sin él. Además, usaremos las flechas izquierda y derecha para controlar el ángulo de la luz y mostrar el efecto.

```kotlin
class Main : IAppLogic {
    ...
    override fun init(window: Window, scene: Scene, render: Render) {
        val wallNoNormalsModelId = "quad-no-normals-model"
        val quadModelNoNormals = ModelLoader.loadModel(
            wallNoNormalsModelId,
            "resources/models/wall/wall_nonormals.obj",
            scene.textureCache
        )
        scene.addModel(quadModelNoNormals)

        val wallLeftEntity = Entity("wallLeftEntity", wallNoNormalsModelId)
        wallLeftEntity.setPosition(-3f, 0f, 0f)
        wallLeftEntity.scale = 2.0f
        wallLeftEntity.updateModelMatrix()
        scene.addEntity(wallLeftEntity)

        val wallModelId = "quad-model"
        val quadModel = ModelLoader.loadModel(
            wallModelId,
            "resources/models/wall/wall.obj",
            scene.textureCache
        )
        scene.addModel(quadModel)

        val wallRightEntity = Entity("wallRightEntity", wallModelId)
        wallRightEntity.setPosition(3f, 0f, 0f)
        wallRightEntity.scale = 2.0f
        wallRightEntity.updateModelMatrix()
        scene.addEntity(wallRightEntity)

        val sceneLights = SceneLights()
        sceneLights.ambientLight.intensity = 0.2f
        val dirLight = sceneLights.dirLight
        dirLight.setPosition(1f, 1f, 0f)
        dirLight.intensity = 1.0f
        scene.sceneLights = sceneLights

        val camera = scene.camera
        camera.moveUp(5.0f)
        camera.addRotation(Math.toRadians(90.0).toFloat(), 0f)

        lightAngle = -35f
    }
    ...
    override fun input(window: Window, scene: Scene, diffTimeMillis: Long, inputConsumed: Boolean) {
        if (inputConsumed) {
            return
        }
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
        if (window.isKeyPressed(GLFW_KEY_LEFT)) {
            lightAngle -= 2.5f
            if (lightAngle < -90f) {
                lightAngle = -90f
            }
        } else if (window.isKeyPressed(GLFW_KEY_RIGHT)) {
            lightAngle += 2.5f
            if (lightAngle > 90f) {
                lightAngle = 90f
            }
        }

        val mouseInput = window.mouseInput
        if (mouseInput.isRightButtonPressed) {
            val displVec = mouseInput.displVec
            camera.addRotation(
                Math.toRadians((-displVec.x * MOUSE_SENSITIVITY).toDouble()).toFloat(),
                Math.toRadians((-displVec.y * MOUSE_SENSITIVITY).toDouble()).toFloat()
            )
        }

        val sceneLights = scene.sceneLights
        val dirLight = sceneLights.dirLight
        val angRad = Math.toRadians(lightAngle.toDouble())
        dirLight.direction.x = Math.sin(angRad).toFloat()
        dirLight.direction.y = Math.cos(angRad).toFloat()
    }
    ...
}

fun main() {
    ...
    val gameEng = Engine("chapter-14", Window.WindowOptions(), main)
    ...
}
```

El resultado se muestra en la siguiente figura.

![Resultado del mapeado de normales](assets/normal_mapping_result.png)

Como puedes ver, el cuadrilátero que tiene aplicada una textura de normales da la impresión de tener más volumen. Aunque en esencia es una superficie plana como el otro cuadrilátero, puedes apreciar la diferencia en cómo se refleja la luz.

[Siguiente capítulo](../chapter-15/chapter-15.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-14) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-14)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
