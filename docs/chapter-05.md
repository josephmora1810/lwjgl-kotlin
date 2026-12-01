# Capítulo 05 - Proyección en perspectiva

En este capítulo aprenderemos dos conceptos importantes: la proyección en perspectiva (para renderizar los objetos lejanos más pequeños que los cercanos) y los uniforms (una estructura similar a un buffer para pasar datos adicionales al shader).

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-05).

## Proyección en perspectiva

Volvamos a nuestro bonito cuadrado coloreado que creamos en el capítulo anterior. Si miras con atención, verás que el cuadrado está distorsionado y aparece como un rectángulo. Incluso puedes cambiar el ancho de la ventana de 600 píxeles a 900 y la distorsión será más evidente. ¿Qué está pasando aquí?

Si revisas el código de nuestro vertex shader, simplemente estamos pasando nuestras coordenadas directamente. Es decir, cuando decimos que un vértice tiene un valor de coordenada x de 0.5, le estamos diciendo a OpenGL que lo dibuje en la posición x 0.5 de nuestra pantalla. La siguiente figura muestra las coordenadas de OpenGL (solo para los ejes x e y).

![Coordenadas](assets/coordinates.png)

Esas coordenadas se mapean, teniendo en cuenta el tamaño de nuestra ventana, a coordenadas de ventana (que tienen el origen en la esquina superior izquierda de la figura anterior). Así, si nuestra ventana tiene un tamaño de 900x580, las coordenadas de OpenGL (1,0) se mapearán a las coordenadas (900, 0), creando un rectángulo en lugar de un cuadrado.

![Rectángulo](assets/rectangle.png)

Pero el problema es más grave que eso. Modifica la coordenada z de nuestro cuadrado de 0.0 a 1.0 y a -1.0. ¿Qué ves? El cuadrado se dibuja exactamente en el mismo lugar sin importar si está desplazado a lo largo del eje z. ¿Por qué ocurre esto? Los objetos que están más lejos deberían dibujarse más pequeños que los objetos que están más cerca. Sin embargo, los estamos dibujando con las mismas coordenadas x e y.

Pero, espera. ¿No debería encargarse de esto la coordenada z? La respuesta es sí y no. La coordenada z le indica a OpenGL que un objeto está más cerca o más lejos, pero OpenGL no sabe nada sobre el tamaño de tu objeto. Podrías tener dos objetos de diferentes tamaños, uno más cercano y pequeño y otro más grande y lejano, que podrían proyectarse correctamente en la pantalla con el mismo tamaño (tendrían las mismas coordenadas x e y pero diferente z). OpenGL simplemente usa las coordenadas que le pasamos, así que debemos encargarnos de esto nosotros mismos. Necesitamos proyectar correctamente nuestras coordenadas.

Ahora que hemos diagnosticado el problema, ¿cómo lo solucionamos? La respuesta es usar una matriz de proyección en perspectiva. La matriz de proyección en perspectiva se encargará de la relación de aspecto (la relación entre el ancho y el alto) de nuestra área de dibujo para que los objetos no se distorsionen. También gestionará la distancia para que los objetos alejados de nosotros se dibujen más pequeños. La matriz de proyección también tendrá en cuenta nuestro campo de visión y la distancia máxima a mostrar.

Para quienes no estén familiarizados con las matrices, una matriz es un arreglo bidimensional de números dispuestos en columnas y filas. Cada número dentro de una matriz se llama elemento. El orden de una matriz es el número de filas y columnas. Por ejemplo, aquí puedes ver una matriz 2x2 (2 filas y 2 columnas).

![Matriz 2x2](assets/2_2_matrix.png)

Las matrices tienen una serie de operaciones básicas que se pueden aplicar sobre ellas (como suma, multiplicación, etc.) que puedes consultar en un libro de matemáticas. La característica principal de las matrices, relacionada con los gráficos 3D, es que son muy útiles para transformar puntos en el espacio.

Puedes pensar en la matriz de proyección como una cámara, que tiene un campo de visión y una distancia mínima y máxima. El área de visión de esa cámara se obtendrá a partir de una pirámide truncada. La siguiente imagen muestra una vista superior de esa área.

![Conceptos de la matriz de proyección](assets/projection_matrix.png)

Una matriz de proyección mapeará correctamente las coordenadas 3D para que puedan representarse adecuadamente en una pantalla 2D. La representación matemática de esa matriz es la siguiente (no te asustes).

![Matriz de proyección](assets/projection_matrix_eq.png)

Donde la relación de aspecto es la relación entre el ancho y el alto de nuestra pantalla ($a=width/height$). Para obtener las coordenadas proyectadas de un punto dado, simplemente tenemos que multiplicar la matriz de proyección por las coordenadas originales. El resultado será otro vector que contendrá la versión proyectada.

Así que necesitamos manejar un conjunto de entidades matemáticas como vectores, matrices e incluir las operaciones que se pueden realizar sobre ellos. Podríamos optar por escribir todo ese código por nuestra cuenta desde cero o usar una biblioteca ya existente. Elegiremos el camino fácil y usaremos una biblioteca específica para trabajar con operaciones matemáticas en LWJGL llamada JOML (Java OpenGL Math Library). Para usar esa biblioteca simplemente tenemos que añadir otra dependencia a nuestro archivo `pom.xml`.

```xml
        <dependency>
            <groupId>org.joml</groupId>
            <artifactId>joml</artifactId>
            <version>${joml.version}</version>
        </dependency>
```

Ahora que todo está configurado, definamos nuestra matriz de proyección. Crearemos una nueva clase llamada `Projection` que se define así:

```kotlin
package org.lwjglb.engine.scene

import org.joml.Matrix4f

class Projection(width: Int, height: Int) {

    companion object {
        private val FOV = Math.toRadians(60.0).toFloat()
        private const val Z_FAR = 1000.0f
        private const val Z_NEAR = 0.01f
    }

    val projMatrix = Matrix4f()

    init {
        updateProjMatrix(width, height)
    }

    fun updateProjMatrix(width: Int, height: Int) {
        projMatrix.setPerspective(FOV, width.toFloat() / height, Z_NEAR, Z_FAR)
    }
}
```

Como puedes ver, se apoya en la clase `Matrix4f` (proporcionada por la biblioteca JOML), la cual ofrece un método para configurar una matriz de proyección en perspectiva llamado `setPerspective`. Este método necesita los siguientes parámetros:

* Campo de visión (*Field of View*): El ángulo del campo de visión en radianes. Para ello simplemente usamos la constante `FOV`.
* Relación de aspecto (*Aspect Ratio*): Es decir, la relación entre el ancho y el alto del renderizado.
* Distancia al plano cercano (*z-near*).
* Distancia al plano lejano (*z-far*).

Almacenaremos una instancia de la clase `Projection` en la clase `Scene` y la inicializaremos en el constructor. Para permitir que la ventana cambie de tamaño, necesitaremos crear un nuevo método en la clase `Scene`, llamado `resize`, para recalcular la matriz de proyección en perspectiva cuando cambien las dimensiones de la ventana.

```kotlin
class Scene(width: Int, height: Int) {
    ...
    val projection: Projection

    init {
        ...
        projection = Projection(width, height)
    }
    ...
    fun resize(width: Int, height: Int) {
        projection.updateProjMatrix(width, height)
    }
}
```

También debemos actualizar `Engine` para adaptarlo a los nuevos parámetros del constructor de la clase `Scene` y para invocar el método `resize`:

```kotlin
class Engine(windowTitle: String, opts: Window.WindowOptions, appLogic: IAppLogic) {
    ...
    init {
        ...
        scene = Scene(window.width, window.height)
        ...
    }
    ...
    private fun resize() {
        scene.resize(window.width, window.height)
    }
    ...
}
```

## Uniforms

Ahora que tenemos la infraestructura para calcular la matriz de proyección en perspectiva, ¿cómo la usamos? Necesitamos usarla en nuestro shader y debe aplicarse a todos los vértices. Al principio, podrías pensar en empaquetarla en la entrada de vértices (como las coordenadas y los colores). En ese caso estaríamos desperdiciando mucho espacio, ya que la matriz de proyección es común a cualquier vértice. También podrías pensar en multiplicar los vértices por la matriz en el código Kotlin. Pero entonces nuestros VBOs serían inútiles y no estaríamos aprovechando la capacidad de procesamiento disponible en la tarjeta gráfica.

La respuesta es usar "uniforms". Los uniforms son variables globales de GLSL que los shaders pueden usar y que emplearemos para pasar datos comunes a todos los elementos o a un modelo. Así que comencemos viendo cómo se usan los uniforms en los programas de shader. Necesitamos modificar el código de nuestro vertex shader, declarar un nuevo uniform llamado `projectionMatrix` y usarlo para calcular la posición proyectada.

```glsl
#version 330

layout (location=0) in vec3 position;
layout (location=1) in vec3 color;

out vec3 outColor;

uniform mat4 projectionMatrix;

void main()
{
    gl_Position = projectionMatrix * vec4(position, 1.0);
    outColor = color;
}
```

Como puedes ver, definimos `projectionMatrix` como una matriz 4x4 y la posición se obtiene multiplicándola por nuestras coordenadas originales. Ahora necesitamos pasar los valores de la matriz de proyección a nuestro shader. Crearemos una nueva clase llamada `UniformsMap` que nos permitirá crear referencias a los uniforms y establecer sus valores. Comienza así:

```kotlin
package org.lwjglb.engine.graph

import org.joml.Matrix4f
import org.lwjgl.opengl.GL20.*
import org.lwjgl.system.MemoryStack

class UniformsMap(private val programId: Int) {

    private val uniforms = mutableMapOf<String, Int>()

    fun createUniform(uniformName: String) {
        val uniformLocation = glGetUniformLocation(programId, uniformName)
        if (uniformLocation < 0) {
            throw RuntimeException("No se pudo encontrar el uniform [$uniformName] en el programa de shader [$programId]")
        }
        uniforms[uniformName] = uniformLocation
    }
    ...
}
```

Como puedes ver, el constructor recibe el identificador del programa de shader y define un `Map` para almacenar las referencias (instancias de `Int`) a los uniforms que se crean en el método `createUniform`. Las referencias de los uniforms se obtienen llamando a la función `glGetUniformLocation`, que recibe dos parámetros:

* El identificador del programa de shader.
* El nombre del uniform (debe coincidir con el definido en el código del shader).

Como puedes ver, la creación del uniform es independiente del tipo de dato asociado a él. Necesitaremos tener métodos separados para los distintos tipos cuando queramos establecer los datos para ese uniform. Por ahora, solo necesitaremos un método para cargar una matriz 4x4:

```kotlin
class UniformsMap(private val programId: Int) {
    ...
    fun setUniform(uniformName: String, value: Matrix4f) {
        MemoryStack.stackPush().use { stack ->
            val location = uniforms[uniformName]
                ?: throw RuntimeException("No se pudo encontrar el uniform [$uniformName]")
            glUniformMatrix4fv(location, false, value.get(stack.mallocFloat(16)))
        }
    }
}
```

Ahora podemos usar el código anterior en la clase `SceneRender`:

```kotlin
class SceneRender {
    ...
    private lateinit var uniformsMap: UniformsMap

    init {
        ...
        createUniforms()
    }
    ...
    private fun createUniforms() {
        uniformsMap = UniformsMap(shaderProgram.programId)
        uniformsMap.createUniform("projectionMatrix")
    }
    ...
    fun render(scene: Scene) {
        ...
        uniformsMap.setUniform("projectionMatrix", scene.projection.projMatrix)
        ...
    }
}
```

Ya casi hemos terminado. Ahora podemos mostrar el cuadrado renderizado correctamente, así que ya puedes ejecutar tu programa y obtendrás un... fondo negro sin ningún cuadrado coloreado. ¿Qué está pasando? ¿Hemos roto algo? Bueno, en realidad no. Recuerda que ahora estamos simulando el efecto de una cámara mirando nuestra escena. Y proporcionamos dos distancias: una hasta el plano más lejano (igual a `1000f`) y otra hasta el plano más cercano (igual a `0.01f`). Nuestras coordenadas eran:

```kotlin
val positions = floatArrayOf(
    -0.5f,  0.5f, 0.0f,
    -0.5f, -0.5f, 0.0f,
     0.5f, -0.5f, 0.0f,
     0.5f,  0.5f, 0.0f
)
```

Es decir, nuestras coordenadas z están fuera de la zona visible. Asignémosles un valor de `-0.05f`. Ahora verás un cuadrado gigante como este:

![Cuadrado 1](assets/square_1.png)

Lo que ocurre ahora es que estamos dibujando el cuadrado demasiado cerca de nuestra cámara. En realidad estamos haciendo zoom sobre él. Si ahora asignamos un valor de `-1.0f` a la coordenada z, ya podremos ver nuestro cuadrado coloreado.

```kotlin
class Main : IAppLogic {
    ...
    override fun init(window: Window, scene: Scene, render: Render) {
        val positions = floatArrayOf(
            -0.5f, 0.5f, -1.0f,
            -0.5f, -0.5f, -1.0f,
            0.5f, -0.5f, -1.0f,
            0.5f, 0.5f, -1.0f
        )
        ...
    }
    ...
}

fun main() {
    ...
    val gameEng = Engine("chapter-05", Window.WindowOptions(), main)
    ...
}
```

![Cuadrado coloreado](assets/square_colored.png)

Si seguimos empujando el cuadrado hacia atrás, veremos que se vuelve más pequeño. Observa también que nuestro cuadrado ya no aparece como un rectángulo.

[Siguiente capítulo](../chapter-06/chapter-06.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-05) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-05)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
