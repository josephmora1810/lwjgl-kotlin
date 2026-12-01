# Capítulo 13 - Niebla

En este capítulo veremos cómo crear un efecto de niebla en nuestro motor de juego. Con este efecto, simularemos cómo los objetos distantes se atenúan y parecen desvanecerse en una niebla densa.

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-13).

## Conceptos

Examinemos primero los atributos que definen la niebla. El primero es el color de la niebla. En el mundo real, la niebla tiene un color gris, pero podemos usar este efecto para simular amplias áreas invadidas por una niebla de distintos colores. El otro atributo es la densidad de la niebla.

Por lo tanto, para aplicar el efecto de niebla, necesitamos encontrar una manera de desvanecer los objetos de nuestra escena 3D hacia el color de la niebla a medida que se alejan de la cámara. Los objetos que están cerca de la cámara no se verán afectados por la niebla, pero los objetos que están lejos no serán distinguibles. Así que necesitamos poder calcular un factor que pueda usarse para mezclar el color de la niebla y el color de cada fragmento para simular ese efecto. Ese factor deberá depender de la distancia a la cámara.

Llamemos a ese factor $fogFactor$, y establezcamos su rango de 0 a 1. Cuando $fogFactor$ es 1, significa que el objeto no se verá afectado por la niebla, es decir, es un objeto cercano. Cuando $fogFactor$ toma el valor 0, significa que los objetos quedarán completamente ocultos en la niebla.

Por lo tanto, la ecuación necesaria para calcular el color de la niebla es:

$$finalColor = (1 - fogFactor) \cdot fogColor + fogFactor \cdot framentColor$$

* $finalColor$ es el color que resulta de aplicar el efecto de niebla.
* $fogFactor$ es el parámetro que controla cómo se mezclan el color de la niebla y el color del fragmento. Básicamente controla la visibilidad del objeto.
* $fogColor$ es el color de la niebla.
* $fragmentColor$ es el color del fragmento sin aplicarle ningún efecto de niebla.

Ahora necesitamos encontrar una manera de calcular $fogFactor$ dependiendo de la distancia. Podemos elegir diferentes modelos, y el primero podría ser usar un modelo lineal. Este es un modelo que, dada una distancia, cambia el valor de `fogFactor` de forma lineal.

El modelo lineal puede definirse mediante los siguientes parámetros:

* $fogStart$: La distancia a la que empiezan a aplicarse los efectos de la niebla.
* $fogFinish$: La distancia a la que los efectos de la niebla alcanzan su valor máximo.
* $distance$: Distancia a la cámara.

Con esos parámetros, la ecuación a aplicar es:

$$\displaystyle fogFactor = \frac{(fogFinish - distance)}{(fogFinish - fogStart)}$$

Para objetos a una distancia menor que $fogStart$, simplemente fijamos el $fogFactor$ a $1$. La siguiente gráfica muestra cómo cambia el $fogFactor$ con la distancia.

![Modelo lineal](assets/linear_model.png)

El modelo lineal es fácil de calcular, pero no es muy realista y no tiene en cuenta la densidad de la niebla. En realidad, la niebla tiende a crecer de forma más suave. Así que el siguiente modelo adecuado es un modelo exponencial. La ecuación para ese modelo es la siguiente:

$$\displaystyle fogFactor = e^{-(distance \cdot fogDensity)^{exponent}} = \frac{1}{e^{(distance \cdot fogDensity)^{exponent}}}$$

Las nuevas variables que entran en juego son:

* $fogDensity$, que modela el grosor o la densidad de la niebla.
* $exponent$, que se usa para controlar qué tan rápido aumenta la niebla con la distancia.

La siguiente imagen muestra dos gráficas para la ecuación anterior con diferentes valores del exponente ($2$ para la línea azul y $4$ para la roja).

![Modelo exponencial](assets/exponential_model.png)

En nuestro código, usaremos una fórmula que establece un valor de dos para el exponente (puedes modificar fácilmente el ejemplo para usar valores diferentes).

## Implementación

Ahora que se ha explicado la teoría podemos ponerla en práctica. Implementaremos el efecto en el shader de fragmentos de la escena (`scene.frag`), ya que allí tenemos todas las variables que necesitamos. Empezaremos definiendo una estructura (`struct`) que modele los atributos de la niebla.

```glsl
...
struct Fog
{
    int activeFog;
    vec3 color;
    float density;
};
...
```

El atributo `active` se usará para activar o desactivar el efecto de niebla. La niebla se pasará al shader mediante otro uniform llamado `fog`.

```glsl
...
uniform Fog fog;
...
```

Crearemos una función llamada `calcFog` que se define así.

```glsl
...
vec4 calcFog(vec3 pos, vec4 color, Fog fog, vec3 ambientLight, DirLight dirLight) {
    vec3 fogColor = fog.color * (ambientLight + dirLight.color * dirLight.intensity);
    float distance = length(pos);
    float fogFactor = 1.0 / exp((distance * fog.density) * (distance * fog.density));
    fogFactor = clamp(fogFactor, 0.0, 1.0);

    vec3 resultColor = mix(fogColor, color.xyz, fogFactor);
    return vec4(resultColor.xyz, color.w);
}
...
```

Como puedes ver, primero calculamos la distancia al vértice. Las coordenadas del vértice están definidas en la variable `pos` y solo necesitamos calcular su longitud. Luego calculamos el factor de niebla usando el modelo exponencial con un exponente de dos (lo que equivale a multiplicarlo dos veces). Acotamos (`clamp`) `fogFactor` a un rango entre $0$ y $1$ y usamos la función `mix`. En GLSL, la función `mix` se utiliza para mezclar el color de la niebla y el color del fragmento (definido por la variable `color`). Es equivalente a aplicar esta ecuación:

$$resultColor = (1 - fogFactor) \cdot fog.color + fogFactor \cdot color$$

También preservamos la componente `w`, la transparencia, del color original. No queremos que esta componente se vea afectada, ya que el fragmento debe mantener su nivel de transparencia.

Al final del shader de fragmentos, después de aplicar todos los efectos de iluminación, simplemente asignamos el valor devuelto al color del fragmento si la niebla está activa.

```glsl
...
    if (fog.activeFog == 1) {
        fragColor = calcFog(outPosition, fragColor, fog, ambientLight.color, dirLight);
    }
...
```

También crearemos una nueva clase llamada `Fog`, que es otro objeto simple (POJO / clase de datos) que contiene los atributos de la niebla.

```kotlin
package org.lwjglb.engine.scene

import org.joml.Vector3f

class Fog(
    var active: Boolean = false,
    var color: Vector3f = Vector3f(),
    var density: Float = 0.0f
)
```

Añadiremos una instancia de `Fog` en la clase `Scene`.

```kotlin
class Scene(width: Int, height: Int) {
    ...
    var fog: Fog = Fog()
    ...
}
```

Ahora tenemos que configurar todos estos elementos en la clase `SceneRender`. Empezamos configurando los valores de los uniforms para la estructura `Fog`:

```kotlin
class SceneRender {
    ...
    private fun createUniforms() {
        ...
        uniformsMap.createUniform("fog.activeFog")
        uniformsMap.createUniform("fog.color")
        uniformsMap.createUniform("fog.density")
    }
    ...
}
```

En el método `render` primero debemos habilitar el blending (mezcla de colores) y luego rellenar el uniform `Fog`:

```kotlin
class SceneRender {
    ...
    fun render(scene: Scene) {
        glEnable(GL_BLEND)
        glBlendEquation(GL_FUNC_ADD)
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
        shaderProgram.bind()
        ...
        val fog = scene.fog
        uniformsMap.setUniform("fog.activeFog", if (fog.active) 1 else 0)
        uniformsMap.setUniform("fog.color", fog.color)
        uniformsMap.setUniform("fog.density", fog.density)
        ...
        shaderProgram.unbind()
        glDisable(GL_BLEND)
    }
    ...
}
```

Por último, modificaremos la clase `Main` para configurar la niebla y usar simplemente un único quad como terreno escalado para mostrar el efecto de la niebla.

```kotlin
fun main() {
    ...
    val gameEng = Engine("chapter-13", Window.WindowOptions(), main)
    ...
}

class Main : IAppLogic {
    ...
    override fun init(window: Window, scene: Scene, render: Render) {
        val terrainModelId = "terrain"
        val terrainModel = ModelLoader.loadModel(
            terrainModelId, "resources/models/terrain/terrain.obj",
            scene.textureCache
        )
        scene.addModel(terrainModel)
        val terrainEntity = Entity("terrainEntity", terrainModelId).apply {
            scale = 100.0f
            updateModelMatrix()
        }
        scene.addEntity(terrainEntity)

        val sceneLights = SceneLights()
        val ambientLight = sceneLights.ambientLight
        ambientLight.intensity = 0.5f
        ambientLight.setColor(0.3f, 0.3f, 0.3f)

        val dirLight = sceneLights.dirLight
        dirLight.setPosition(0f, 1f, 0f)
        dirLight.intensity = 1.0f
        scene.sceneLights = sceneLights

        val skyBox = SkyBox("resources/models/skybox/skybox.obj", scene.textureCache)
        skyBox.skyBoxEntity.scale = 50f
        scene.skyBox = skyBox

        scene.fog = Fog(true, Vector3f(0.5f, 0.5f, 0.5f), 0.95f)

        scene.camera.moveUp(0.1f)
    }
    ...
    override fun update(window: Window, scene: Scene, diffTimeMillis: Long) {
        // No hay nada que hacer aquí
    }
}
```

Un aspecto importante que conviene destacar es que debemos elegir el color de la niebla con cuidado. Esto es aún más importante cuando no tenemos skybox sino un fondo de color fijo. Deberíamos configurar el color de la niebla igual al color de limpieza (clear color). Si descomentas el código que renderiza el skybox y vuelves a ejecutar el ejemplo obtendrás algo como esto.

Deberías poder ver algo como esto:

![Niebla](assets/fog.png)

[Siguiente capítulo](../chapter-14/chapter-14.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-13) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-13)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
