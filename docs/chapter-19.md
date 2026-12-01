# Capítulo 19 - Sombreado diferido

Hasta ahora, la forma en que renderizamos una escena 3D se denomina renderizado directo (*forward rendering*). Primero renderizamos los objetos 3D y aplicamos las texturas y los efectos de iluminación en un *fragment shader*. Este método no es muy eficiente si tenemos una pasada de *fragment shader* compleja con muchas luces y efectos elaborados. Además, podemos acabar aplicando estos efectos a fragmentos que más tarde se descartarán debido a la prueba de profundidad (aunque esto no es del todo cierto si habilitamos la [prueba temprana de fragmentos](https://www.khronos.org/opengl/wiki/Early_Fragment_Test)).

Para paliar los problemas descritos anteriormente, podemos cambiar la forma de renderizar la escena utilizando una técnica llamada sombreado diferido (*deferred shading*). Con el sombreado diferido primero renderizamos en un búfer la información geométrica que se requerirá en etapas posteriores (en el *fragment shader*). Los cálculos complejos requeridos por el *fragment shader* se posponen —se difieren— a una etapa posterior utilizando la información almacenada en esos búferes.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-19).

## Conceptos

El sombreado diferido requiere realizar dos pasadas de renderizado. La primera es la pasada de geometría, donde renderizamos la escena en un búfer que contendrá la siguiente información:

* Valor de profundidad.
* Los colores difusos y el factor de reflectancia para cada posición.
* La componente especular para cada posición.
* Las normales en cada posición (también en el sistema de coordenadas de vista de luz).

Toda esa información se almacena en un búfer llamado *G-Buffer*.

La segunda pasada se llama pasada de iluminación. Esta pasada toma un *quad* que ocupa toda la pantalla y genera la información de color para cada fragmento utilizando la información contenida en el *G-Buffer*. Cuando vayamos a realizar la pasada de iluminación, la prueba de profundidad ya habrá eliminado todos los datos de la escena que no serían visibles. Por lo tanto, el número de operaciones a realizar queda restringido a lo que se mostrará en pantalla.

Quizá te preguntes si realizar pasadas de renderizado adicionales supondrá un aumento del rendimiento o no. La respuesta es que depende. El sombreado diferido suele usarse cuando tienes muchas pasadas de luz diferentes. En ese caso, los pasos de renderizado adicionales quedan compensados por la reducción de operaciones que se realizarán en el *fragment shader*.

## G-Buffer

Así que empecemos a programar. La primera tarea que realizaremos será crear una nueva clase para el *G-Buffer*. La clase, llamada `GBuffer`, se define así:

```kotlin
package org.lwjglb.engine.graph

import org.lwjgl.opengl.GL30
import org.lwjgl.system.MemoryStack
import org.lwjglb.engine.Window
import java.nio.ByteBuffer
import org.lwjgl.opengl.GL30.*

class GBuffer(window: Window) {

    companion object {
        private const val TOTAL_TEXTURES = 4
    }

    val gBufferId: Int
    val height: Int
    val textureIds: IntArray
    val width: Int
    ...
}
```

La clase define una constante que modela el número máximo de búferes a utilizar, el identificador asociado al propio *G-Buffer* y un arreglo para los búferes individuales. También se almacena el tamaño de las texturas.

Revisemos el constructor:

```kotlin
class GBuffer(window: Window) {
    ...
    init {
        gBufferId = glGenFramebuffers()
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, gBufferId)

        textureIds = IntArray(TOTAL_TEXTURES)
        glGenTextures(textureIds)

        this.width = window.width
        this.height = window.height

        for (i in 0 until TOTAL_TEXTURES) {
            glBindTexture(GL_TEXTURE_2D, textureIds[i])
            val attachmentType: Int
            if (i == TOTAL_TEXTURES - 1) {
                glTexImage2D(
                    GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT32F, width, height, 0,
                    GL_DEPTH_COMPONENT, GL_FLOAT, null as ByteBuffer?
                )
                attachmentType = GL_DEPTH_ATTACHMENT
            } else {
                glTexImage2D(
                    GL_TEXTURE_2D, 0, GL_RGBA32F, width, height, 0,
                    GL_RGBA, GL_FLOAT, null as ByteBuffer?
                )
                attachmentType = GL_COLOR_ATTACHMENT0 + i
            }
            glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST.toFloat())
            glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST.toFloat())

            glFramebufferTexture2D(GL_FRAMEBUFFER, attachmentType, GL_TEXTURE_2D, textureIds[i], 0)
        }

        MemoryStack.stackPush().use { stack ->
            val intBuff = stack.mallocInt(TOTAL_TEXTURES)
            for (i in 0 until TOTAL_TEXTURES) {
                intBuff.put(i, GL_COLOR_ATTACHMENT0 + i)
            }
            glDrawBuffers(intBuff)
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0)
    }
    ...
}
```

Lo primero que hacemos es crear un *frame buffer*. Recuerda que un *frame buffer* es simplemente un objeto de OpenGL que puede usarse para operaciones de renderizado en lugar de renderizar en la pantalla. Luego generamos un conjunto de texturas (4 texturas), que quedarán asociadas al *frame buffer*.

Después de eso, usamos un bucle `for` para inicializar las texturas. Tenemos los siguientes tipos:

* “Texturas regulares”, que almacenarán posiciones, normales, la componente difusa, etc.
* Una textura para almacenar el búfer de profundidad. Esta será nuestra última textura.

Una vez inicializada la textura, habilitamos el muestreo para ellas y las adjuntamos al *frame buffer*. Cada textura se adjunta usando un identificador que empieza en `GL_COLOR_ATTACHMENT0`. Cada textura incrementa en uno ese identificador, de modo que las posiciones se adjuntan usando `GL_COLOR_ATTACHMENT0`, la componente difusa usa `GL_COLOR_ATTACHMENT1` (que es `GL_COLOR_ATTACHMENT0 + 1`), y así sucesivamente.

Una vez creadas todas las texturas, necesitamos habilitarlas para que puedan ser utilizadas por el *fragment shader* al renderizar. Esto se hace con la llamada `glDrawBuffers`. Simplemente le pasamos el arreglo con los identificadores de los adjuntos de color utilizados (`GL_COLOR_ATTACHMENT0` a `GL_COLOR_ATTACHMENT5`).

El resto de la clase son únicamente los métodos *getter* (expuestos mediante propiedades `val` en Kotlin) y el método de limpieza.

```kotlin
class GBuffer(window: Window) {
    ...
    fun cleanUp() {
        glDeleteFramebuffers(gBufferId)
        textureIds.forEach { GL30.glDeleteTextures(it) }
    }
}
```

## Pasada de geometría

Examinemos los cambios que necesitamos aplicar al realizar la pasada de geometría. Aplicaremos estos cambios a la clase `SceneRender` y a los *shaders* asociados. Empezando por la clase `SceneRender`, necesitamos eliminar las constantes de luz y los *uniforms* de luz, ya que no se utilizarán en esta pasada (tampoco usaremos el color ambiental para los materiales por simplicidad, así que también debemos eliminar ese *uniform* y el *uniform* de entidad seleccionada):

```kotlin
class SceneRender {

    private lateinit var shaderProgram: ShaderProgram
    private lateinit var uniformsMap: UniformsMap
    ...
    private fun createUniforms() {
        uniformsMap = UniformsMap(shaderProgram.programId)
        uniformsMap.createUniform("projectionMatrix")
        uniformsMap.createUniform("modelMatrix")
        uniformsMap.createUniform("viewMatrix")
        uniformsMap.createUniform("bonesMatrices")
        uniformsMap.createUniform("txtSampler")
        uniformsMap.createUniform("normalSampler")
        uniformsMap.createUniform("material.diffuse")
        uniformsMap.createUniform("material.specular")
        uniformsMap.createUniform("material.reflectance")
        uniformsMap.createUniform("material.hasNormalMap")
    }
    ...
}
```

El método `render` se define así:

```kotlin
class SceneRender {
    ...
    fun render(scene: Scene, gBuffer: GBuffer) {
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, gBuffer.gBufferId)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        glViewport(0, 0, gBuffer.width, gBuffer.height)
        glDisable(GL_BLEND)

        shaderProgram.bind()

        uniformsMap.setUniform("projectionMatrix", scene.projection.projMatrix)
        uniformsMap.setUniform("viewMatrix", scene.camera.viewMatrix)

        uniformsMap.setUniform("txtSampler", 0)
        uniformsMap.setUniform("normalSampler", 1)

        val models = scene.modelMap.values
        val textureCache = scene.textureCache
        for (model in models) {
            val entities = model.entitiesList

            for (material in model.materialList) {
                uniformsMap.setUniform("material.diffuse", material.diffuseColor)
                uniformsMap.setUniform("material.specular", material.specularColor)
                uniformsMap.setUniform("material.reflectance", material.reflectance)
                val normalMapPath = material.normalMapPath
                val hasNormalMapPath = normalMapPath != null
                uniformsMap.setUniform("material.hasNormalMap", if (hasNormalMapPath) 1 else 0)
                val texture = textureCache.getTexture(material.texturePath)
                glActiveTexture(GL_TEXTURE0)
                texture.bind()
                if (normalMapPath != null) {
                    val normalMapTexture = textureCache.getTexture(normalMapPath)
                    glActiveTexture(GL_TEXTURE1)
                    normalMapTexture.bind()
                }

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
                        glDrawElements(GL_TRIANGLES, mesh.numVertices, GL_UNSIGNED_INT, 0L)
                    }
                }
            }
        }

        glBindVertexArray(0)
        glEnable(GL_BLEND)
        shaderProgram.unbind()
    }
}
```

Puedes ver que ahora recibimos una instancia de `GBuffer` como parámetro del método. Ese búfer es donde realizaremos el renderizado, por lo que primero lo vinculamos llamando a `glBindFramebuffer`. Después de eso, limpiamos dicho búfer y deshabilitamos el mezclado (*blending*). Al usar renderizado diferido, los objetos transparentes son un poco complicados. El enfoque sería renderizarlos en la pasada de luz o descartarlos en la pasada de geometría. Como puedes observar, hemos eliminado todo el código de configuración de los *uniforms* de las luces.

El único cambio en el *vertex shader* (`scene.vert`) es que ahora la posición de vista es un vector de cuatro componentes (`vec4`):

```glsl
#version 330
...
out vec4 outViewPosition;
...
void main()
{
    ...
    outWorldPosition = modelMatrix * initPos;
    outViewPosition  = viewMatrix * outWorldPosition;
    gl_Position   = projectionMatrix * outViewPosition;
    outNormal     = normalize(modelViewMatrix * initNormal).xyz;
    outTangent    = normalize(modelViewMatrix * initTangent).xyz;
    outBitangent  = normalize(modelViewMatrix * initBitangent).xyz;
    outTextCoord  = texCoord;
}
```

El *fragment shader* (`scene.frag`) se ha simplificado mucho:

```glsl
#version 330

in vec3 outNormal;
in vec3 outTangent;
in vec3 outBitangent;
in vec2 outTextCoord;
in vec4 outViewPosition;
in vec4 outWorldPosition;

layout (location = 0) out vec4 buffAlbedo;
layout (location = 1) out vec4 buffNormal;
layout (location = 2) out vec4 buffSpecular;

struct Material
{
    vec4 diffuse;
    vec4 specular;
    float reflectance;
    int hasNormalMap;
};

uniform sampler2D txtSampler;
uniform sampler2D normalSampler;
uniform Material material;

vec3 calcNormal(vec3 normal, vec3 tangent, vec3 bitangent, vec2 textCoords) {
    mat3 TBN = mat3(tangent, bitangent, normal);
    vec3 newNormal = texture(normalSampler, textCoords).rgb;
    newNormal = normalize(newNormal * 2.0 - 1.0);
    newNormal = normalize(TBN * newNormal);
    return newNormal;
}

void main() {
    vec4 text_color = texture(txtSampler, outTextCoord);
    vec4 diffuse = text_color + material.diffuse;
    if (diffuse.a < 0.5) {
        discard;
    }
    vec4 specular = text_color + material.specular;

    vec3 normal = outNormal;
    if (material.hasNormalMap > 0) {
        normal = calcNormal(outNormal, outTangent, outBitangent, outTextCoord);
    }

    buffAlbedo   = vec4(diffuse.xyz, material.reflectance);
    buffNormal   = vec4(0.5 * normal + 0.5, 1.0);
    buffSpecular = specular;
}
```

Las líneas más relevantes son:

```glsl
...
layout (location = 0) out vec4 buffAlbedo;
layout (location = 1) out vec4 buffNormal;
layout (location = 2) out vec4 buffSpecular;
...
```

Aquí es donde hacemos referencia a las texturas en las que escribirá este *fragment shader*. Como puedes ver, simplemente volcamos el color difuso (que puede ser el color de la textura asociada o de una componente del material), la componente especular, la normal y los valores de profundidad para el mapa de sombras. Notarás que no almacenamos la posición en las texturas; esto se debe a que podemos reconstruir la posición del fragmento usando los valores de profundidad. Veremos cómo se puede hacer esto en la pasada de iluminación.

NOTA ADICIONAL: Hemos simplificado la definición de la clase `Material` eliminando la componente de color ambiental.

Si depuras la ejecución de ejemplo con un depurador de OpenGL (como RenderDoc), puedes visualizar las texturas generadas durante la pasada de geometría. La textura de albedo se verá así:

![Textura de albedo](assets/buffAlbedo_texture.png)

La textura que guarda los valores de las normales se verá así:

![Textura de normales](assets/buffNormal_texture.png)

La textura que guarda los valores de los colores especulares se verá así:

![Textura especular](assets/buffSpecular_texture.png)

Y finalmente, la textura de profundidad se verá así:

![Textura de profundidad](assets/depth_texture.png)

## Pase de iluminación

Para realizar el pase de iluminación, crearemos una nueva clase llamada `LightsRender` que comienza así:

```kotlin
package org.lwjglb.engine.graph

import org.joml.*
import org.lwjglb.engine.scene.*
import org.lwjglb.engine.scene.lights.*
import org.lwjgl.opengl.GL11.*
import org.lwjgl.opengl.GL14.*
import org.lwjgl.opengl.GL30.*

class LightsRender {
    companion object {
        private const val MAX_POINT_LIGHTS = 5
        private const val MAX_SPOT_LIGHTS = 5
    }

    private val shaderProgram: ShaderProgram
    private val quadMesh: QuadMesh
    private lateinit var uniformsMap: UniformsMap

    init {
        val shaderModuleDataList = listOf(
            ShaderProgram.ShaderModuleData("resources/shaders/lights.vert", GL_VERTEX_SHADER),
            ShaderProgram.ShaderModuleData("resources/shaders/lights.frag", GL_FRAGMENT_SHADER)
        )
        shaderProgram = ShaderProgram(shaderModuleDataList)
        quadMesh = QuadMesh()
        createUniforms()
    }

    fun cleanup() {
        quadMesh.cleanup()
        shaderProgram.cleanup()
    }
    ...
}
```

Puedes ver que, además de crear un nuevo programa de shaders, definimos un nuevo atributo de la clase `QuadMesh` (que aún no se ha definido). Antes de analizar el método `render`, pensemos un poco en cómo renderizaremos las luces. Necesitamos usar el contenido del G-Buffer, pero para poder usarlo, primero tenemos que renderizar algo. Pero, si ya hemos dibujado la escena, ¿qué vamos a renderizar ahora? La respuesta es sencilla: solo necesitamos renderizar un quad que cubra toda la pantalla. Para cada fragmento de ese quad, usaremos los datos contenidos en el G-Buffer y generaremos el color de salida correcto. Aquí es donde entra en juego la clase `QuadMesh`, que simplemente define un quad que se usará para renderizar en el pase de iluminación y se define así:

```kotlin
package org.lwjglb.engine.graph

import org.lwjgl.opengl.GL30.*
import org.lwjgl.system.*

class QuadMesh {

    val numVertices: Int
    val vaoId: Int
    private val vboIdList = mutableListOf<Int>()

    init {
        val positions = floatArrayOf(
            -1.0f, 1.0f, 0.0f,
            1.0f, 1.0f, 0.0f,
            -1.0f, -1.0f, 0.0f,
            1.0f, -1.0f, 0.0f
        )
        val textCoords = floatArrayOf(
            0.0f, 1.0f,
            1.0f, 1.0f,
            0.0f, 0.0f,
            1.0f, 0.0f
        )
        val indices = intArrayOf(0, 2, 1, 1, 2, 3)
        numVertices = indices.size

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

    fun cleanup() {
        vboIdList.forEach { glDeleteBuffers(it) }
        glDeleteVertexArrays(vaoId)
    }
}
```

Como puedes ver, solo necesitamos los atributos de posición y de coordenadas de textura (para acceder correctamente a las texturas del G-Buffer). Volviendo a la clase `LightsRender`, necesitamos un método para crear los uniforms, que como verás, restaura los uniforms de luz usados anteriormente en la clase `SceneRender` más un conjunto de nuevos uniforms para mapear las texturas del G-Buffer (`albedoSampler`, `normalSampler`, `specularSampler` y `depthSampler`). Además de eso, necesitaremos nuevos uniforms para calcular la posición del fragmento a partir de los valores de profundidad, tales como `invProjectionMatrix` e `invViewMatrix`. Veremos en el código de los shaders cómo se utilizarán.

```kotlin
class LightsRender {
    ...
    private fun createUniforms() {
        uniformsMap = UniformsMap(shaderProgram.programId)
        uniformsMap.createUniform("albedoSampler")
        uniformsMap.createUniform("normalSampler")
        uniformsMap.createUniform("specularSampler")
        uniformsMap.createUniform("depthSampler")
        uniformsMap.createUniform("invProjectionMatrix")
        uniformsMap.createUniform("invViewMatrix")
        uniformsMap.createUniform("ambientLight.factor")
        uniformsMap.createUniform("ambientLight.color")

        for (i in 0 until MAX_POINT_LIGHTS) {
            val name = "pointLights[$i]"
            uniformsMap.createUniform("$name.position")
            uniformsMap.createUniform("$name.color")
            uniformsMap.createUniform("$name.intensity")
            uniformsMap.createUniform("$name.att.constant")
            uniformsMap.createUniform("$name.att.linear")
            uniformsMap.createUniform("$name.att.exponent")
        }
        for (i in 0 until MAX_SPOT_LIGHTS) {
            val name = "spotLights[$i]"
            uniformsMap.createUniform("$name.pl.position")
            uniformsMap.createUniform("$name.pl.color")
            uniformsMap.createUniform("$name.pl.intensity")
            uniformsMap.createUniform("$name.pl.att.constant")
            uniformsMap.createUniform("$name.pl.att.linear")
            uniformsMap.createUniform("$name.pl.att.exponent")
            uniformsMap.createUniform("$name.conedir")
            uniformsMap.createUniform("$name.cutoff")
        }

        uniformsMap.createUniform("dirLight.color")
        uniformsMap.createUniform("dirLight.direction")
        uniformsMap.createUniform("dirLight.intensity")

        uniformsMap.createUniform("fog.activeFog")
        uniformsMap.createUniform("fog.color")
        uniformsMap.createUniform("fog.density")

        for (i in 0 until CascadeShadow.SHADOW_MAP_CASCADE_COUNT) {
            uniformsMap.createUniform("shadowMap_$i")
            uniformsMap.createUniform("cascadeshadows[$i].projViewMatrix")
            uniformsMap.createUniform("cascadeshadows[$i].splitDistance")
        }
    }
    ...
}
```

El método `render` se define así:

```kotlin
class LightsRender {
    ...
    fun render(scene: Scene, shadowRender: ShadowRender, gBuffer: GBuffer) {
        shaderProgram.bind()

        updateLights(scene)

        // Enlazar las texturas del G-Buffer
        val textureIds = gBuffer.textureIds
        val numTextures = textureIds?.size ?: 0
        for (i in 0 until numTextures) {
            glActiveTexture(GL_TEXTURE0 + i)
            glBindTexture(GL_TEXTURE_2D, textureIds[i])
        }

        uniformsMap.setUniform("albedoSampler", 0)
        uniformsMap.setUniform("normalSampler", 1)
        uniformsMap.setUniform("specularSampler", 2)
        uniformsMap.setUniform("depthSampler", 3)

        val fog = scene.fog
        uniformsMap.setUniform("fog.activeFog", if (fog.isActive) 1 else 0)
        uniformsMap.setUniform("fog.color", fog.color)
        uniformsMap.setUniform("fog.density", fog.density)

        val start = 4
        val cascadeShadows = shadowRender.cascadeShadows
        for (i in 0 until CascadeShadow.SHADOW_MAP_CASCADE_COUNT) {
            glActiveTexture(GL_TEXTURE0 + start + i)
            uniformsMap.setUniform("shadowMap_$i", start + i)
            val cascadeShadow = cascadeShadows[i]
            uniformsMap.setUniform("cascadeshadows[$i].projViewMatrix", cascadeShadow.projViewMatrix)
            uniformsMap.setUniform("cascadeshadows[$i].splitDistance", cascadeShadow.splitDistance)
        }
        shadowRender.shadowBuffer.bindTextures(GL_TEXTURE0 + start)

        uniformsMap.setUniform("invProjectionMatrix", scene.projection.invProjMatrix)
        uniformsMap.setUniform("invViewMatrix", scene.camera.invViewMatrix)

        glBindVertexArray(quadMesh.vaoId)
        glDrawElements(GL_TRIANGLES, quadMesh.numVertices, GL_UNSIGNED_INT, 0)

        shaderProgram.unbind()
    }
    ...
}
```

Después de actualizar las luces, activamos las texturas que contienen los resultados del pase de geometría. Después de eso, establecemos los uniforms de la niebla y de las sombras en cascada y dibujamos únicamente un quad.

Entonces, ¿cómo luce el vertex shader para el pase de iluminación (`lights.vert`)?

```glsl
#version 330

layout (location=0) in vec3 inPos;
layout (location=1) in vec2 inCoord;

out vec2 outTextCoord;

void main()
{
    outTextCoord = inCoord;
    gl_Position = vec4(inPos, 1.0f);
}
```

El código anterior simplemente pasa los vértices directamente y envía las coordenadas de textura al fragment shader. El fragment shader (`lights.frag`) se define así:

```glsl
#version 330

const int MAX_POINT_LIGHTS = 5;
const int MAX_SPOT_LIGHTS = 5;
const float SPECULAR_POWER = 10;
const int NUM_CASCADES = 3;
const float BIAS = 0.0005;
const float SHADOW_FACTOR = 0.25;

in vec2 outTextCoord;
out vec4 fragColor;

struct Attenuation
{
    float constant;
    float linear;
    float exponent;
};
struct AmbientLight
{
    float factor;
    vec3 color;
};
struct PointLight {
    vec3 position;
    vec3 color;
    float intensity;
    Attenuation att;
};
struct SpotLight
{
    PointLight pl;
    vec3 conedir;
    float cutoff;
};
struct DirLight
{
    vec3 color;
    vec3 direction;
    float intensity;
};
struct Fog
{
    int activeFog;
    vec3 color;
    float density;
};
struct CascadeShadow {
    mat4 projViewMatrix;
    float splitDistance;
};

uniform sampler2D albedoSampler;
uniform sampler2D normalSampler;
uniform sampler2D specularSampler;
uniform sampler2D depthSampler;

uniform mat4 invProjectionMatrix;
uniform mat4 invViewMatrix;

uniform AmbientLight ambientLight;
uniform PointLight pointLights[MAX_POINT_LIGHTS];
uniform SpotLight spotLights[MAX_SPOT_LIGHTS];
uniform DirLight dirLight;
uniform Fog fog;
uniform CascadeShadow cascadeshadows[NUM_CASCADES];
uniform sampler2D shadowMap_0;
uniform sampler2D shadowMap_1;
uniform sampler2D shadowMap_2;

vec4 calcAmbient(AmbientLight ambientLight, vec4 ambient) {
    return vec4(ambientLight.factor * ambientLight.color, 1) * ambient;
}

vec4 calcLightColor(vec4 diffuse, vec4 specular, float reflectance, vec3 lightColor, float light_intensity, vec3 position, vec3 to_light_dir, vec3 normal) {
    vec4 diffuseColor = vec4(0, 0, 0, 1);
    vec4 specColor = vec4(0, 0, 0, 1);

    // Luz difusa
    float diffuseFactor = max(dot(normal, to_light_dir), 0.0);
    diffuseColor = diffuse * vec4(lightColor, 1.0) * light_intensity * diffuseFactor;

    // Luz especular
    vec3 camera_direction = normalize(-position);
    vec3 from_light_dir = -to_light_dir;
    vec3 reflected_light = normalize(reflect(from_light_dir, normal));
    float specularFactor = max(dot(camera_direction, reflected_light), 0.0);
    specularFactor = pow(specularFactor, SPECULAR_POWER);
    specColor = specular * light_intensity  * specularFactor * reflectance * vec4(lightColor, 1.0);

    return (diffuseColor + specColor);
}

vec4 calcPointLight(vec4 diffuse, vec4 specular, float reflectance, PointLight light, vec3 position, vec3 normal) {
    vec3 light_direction = light.position - position;
    vec3 to_light_dir  = normalize(light_direction);
    vec4 light_color = calcLightColor(diffuse, specular, reflectance, light.color, light.intensity, position, to_light_dir, normal);

    // Aplicar atenuación
    float distance = length(light_direction);
    float attenuationInv = light.att.constant + light.att.linear * distance +
    light.att.exponent * distance * distance;
    return light_color / attenuationInv;
}

vec4 calcSpotLight(vec4 diffuse, vec4 specular, float reflectance, SpotLight light, vec3 position, vec3 normal) {
    vec3 light_direction = light.pl.position - position;
    vec3 to_light_dir  = normalize(light_direction);
    vec3 from_light_dir  = -to_light_dir;
    float spot_alfa = dot(from_light_dir, normalize(light.conedir));

    vec4 color = vec4(0, 0, 0, 0);

    if (spot_alfa > light.cutoff)
    {
        color = calcPointLight(diffuse, specular, reflectance, light.pl, position, normal);
        color *= (1.0 - (1.0 - spot_alfa)/(1.0 - light.cutoff));
    }
    return color;
}

vec4 calcDirLight(vec4 diffuse, vec4 specular, float reflectance, DirLight light, vec3 position, vec3 normal) {
    return calcLightColor(diffuse, specular, reflectance, light.color, light.intensity, position, normalize(light.direction), normal);
}

vec4 calcFog(vec3 pos, vec4 color, Fog fog, vec3 ambientLight, DirLight dirLight) {
    vec3 fogColor = fog.color * (ambientLight + dirLight.color * dirLight.intensity);
    float distance = length(pos);
    float fogFactor = 1.0 / exp((distance * fog.density) * (distance * fog.density));
    fogFactor = clamp(fogFactor, 0.0, 1.0);

    vec3 resultColor = mix(fogColor, color.xyz, fogFactor);
    return vec4(resultColor.xyz, color.w);
}

float textureProj(vec4 shadowCoord, vec2 offset, int idx) {
    float shadow = 1.0;

    if (shadowCoord.z > -1.0 && shadowCoord.z < 1.0) {
        float dist = 0.0;
        if (idx == 0) {
            dist = texture(shadowMap_0, vec2(shadowCoord.xy + offset)).r;
        } else if (idx == 1) {
            dist = texture(shadowMap_1, vec2(shadowCoord.xy + offset)).r;
        } else {
            dist = texture(shadowMap_2, vec2(shadowCoord.xy + offset)).r;
        }
        if (shadowCoord.w > 0 && dist < shadowCoord.z - BIAS) {
            shadow = SHADOW_FACTOR;
        }
    }
    return shadow;
}

float calcShadow(vec4 worldPosition, int idx) {
    vec4 shadowMapPosition = cascadeshadows[idx].projViewMatrix * worldPosition;
    float shadow = 1.0;
    vec4 shadowCoord = (shadowMapPosition / shadowMapPosition.w) * 0.5 + 0.5;
    shadow = textureProj(shadowCoord, vec2(0, 0), idx);
    return shadow;
}

void main()
{
    vec4 albedoSamplerValue = texture(albedoSampler, outTextCoord);
    vec3 albedo  = albedoSamplerValue.rgb;
    vec4 diffuse = vec4(albedo, 1);

    float reflectance = albedoSamplerValue.a;
    vec3 normal = normalize(2.0 * texture(normalSampler, outTextCoord).rgb  - 1.0);
    vec4 specular = texture(specularSampler, outTextCoord);

    // Recuperar la posición a partir de la profundidad
    float depth = texture(depthSampler, outTextCoord).x * 2.0 - 1.0;
    if (depth == 1) {
        discard;
    }
    vec4 clip      = vec4(outTextCoord.x * 2.0 - 1.0, outTextCoord.y * 2.0 - 1.0, depth, 1.0);
    vec4 view_w    = invProjectionMatrix * clip;
    vec3 view_pos  = view_w.xyz / view_w.w;
    vec4 world_pos = invViewMatrix * vec4(view_pos, 1);

    vec4 diffuseSpecularComp = calcDirLight(diffuse, specular, reflectance, dirLight, view_pos, normal);

    int cascadeIndex = 0;
    for (int i=0; i<NUM_CASCADES - 1; i++) {
        if (view_pos.z < cascadeshadows[i].splitDistance) {
            cascadeIndex = i + 1;
        }
    }
    float shadowFactor = calcShadow(world_pos, cascadeIndex);

    for (int i=0; i<MAX_POINT_LIGHTS; i++) {
        if (pointLights[i].intensity > 0) {
            diffuseSpecularComp += calcPointLight(diffuse, specular, reflectance, pointLights[i], view_pos, normal);
        }
    }

    for (int i=0; i<MAX_SPOT_LIGHTS; i++) {
        if (spotLights[i].pl.intensity > 0) {
            diffuseSpecularComp += calcSpotLight(diffuse, specular, reflectance, spotLights[i], view_pos, normal);
        }
    }
    vec4 ambient = calcAmbient(ambientLight, diffuse);
    fragColor = ambient + diffuseSpecularComp;
    fragColor.rgb = fragColor.rgb * shadowFactor;

    if (fog.activeFog == 1) {
        fragColor = calcFog(view_pos, fragColor, fog, ambientLight.color, dirLight);
    }
}
```

Como puedes ver, contiene funciones que deberían resultarte familiares. Se usaron en capítulos anteriores en el fragment shader de la escena. Las cosas importantes a tener en cuenta aquí son las siguientes líneas:

```glsl
uniform sampler2D albedoSampler;
uniform sampler2D normalSampler;
uniform sampler2D specularSampler;
uniform sampler2D depthSampler;
```

Primero muestreamos el albedo, el mapa de normales (convirtiendo del rango \[0, -1] al rango \[-1, 1]) y el adjunto especular según las coordenadas del fragmento actual. Además de eso, hay un fragmento de código que puede parecerte nuevo. Necesitamos la posición del fragmento para realizar los cálculos de iluminación. Pero no tenemos adjuntos de posición. Aquí es donde entran en juego el adjunto de profundidad y la matriz de proyección inversa. Con esa información podemos reconstruir la posición en el mundo (coordenadas en el espacio de vista) sin necesidad de tener otro adjunto que almacene la posición. Verás en otros tutoriales que configuran un adjunto específico para las posiciones, pero es mucho más eficiente hacerlo de esta manera. Recuerda siempre que cuanta menos memoria consuman los adjuntos diferidos, mejor. Con toda esa información simplemente iteramos sobre las luces para calcular la contribución lumínica al color final.

El resto del código es bastante similar al del fragment shader del renderizado de la escena.

Finalmente, necesitamos actualizar la clase `Render` para usar las nuevas clases:

```kotlin
class Render(window: Window) {
    ...
    private val gBuffer: GBuffer
    ...
    private val lightsRender: LightsRender
    ...
    init {
        ...
        lightsRender = LightsRender()
        gBuffer = GBuffer(window)
    }

    fun cleanup() {
        ...
        lightsRender.cleanup()
        gBuffer.cleanUp()
    }

    private fun lightRenderFinish() {
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
    }

    private fun lightRenderStart(window: Window) {
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        glViewport(0, 0, window.width, window.height)

        glEnable(GL_BLEND)
        glBlendEquation(GL_FUNC_ADD)
        glBlendFunc(GL_ONE, GL_ONE)

        glBindFramebuffer(GL_READ_FRAMEBUFFER, gBuffer.gBufferId)
    }

    fun render(window: Window, scene: Scene) {
        shadowRender.render(scene)
        sceneRender.render(scene, gBuffer)
        lightRenderStart(window)
        lightsRender.render(scene, shadowRender, gBuffer)
        skyBoxRender.render(scene)
        lightRenderFinish()
        guiRender.render(scene)
    }

    fun resize(width: Int, height: Int) {
        guiRender.resize(width, height)
    }
}
```

Al final podrás ver algo como esto:

![Resultado de las sombras](assets/chapter-19_result_shadows.png)

[Siguiente capítulo](../chapter-20/chapter-20.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-19) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-19)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
