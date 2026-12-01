# Capítulo 11 - Luces

En este capítulo aprenderemos a añadir iluminación a nuestro motor de juegos 3D. No implementaremos un modelo de iluminación físicamente perfecto porque, dejando a un lado su complejidad, requeriría una cantidad tremenda de recursos de cómputo. En su lugar, implementaremos una aproximación que ofrecerá resultados decentes, utilizando un algoritmo llamado sombreado de Phong (*Phong shading*, desarrollado por Bui Tuong Phong). Otro aspecto importante a señalar es que solo modelaremos las luces, pero no modelaremos las sombras que deberían generar dichas luces (esto se hará en otro capítulo).

Puedes encontrar el código fuente completo de este capítulo [aquí](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-11).

## Algunos conceptos

Antes de empezar, definamos algunos tipos de luz:

* **Luz puntual (*Point light*)**: este tipo de luz modela una fuente luminosa que se emite de manera uniforme desde un punto en el espacio en todas direcciones.
* **Luz focal o foco (*Spot light*)**: este tipo de luz modela una fuente luminosa que se emite desde un punto en el espacio, pero en lugar de emitirse en todas direcciones queda restringida a un cono.
* **Luz direccional (*Directional light*)**: este tipo de luz modela la luz que recibimos del sol; todos los objetos en el espacio 3D reciben rayos de luz paralelos procedentes de una dirección específica. Sin importar si el objeto está cerca o lejos, todos los rayos de luz inciden sobre los objetos con el mismo ángulo.
* **Luz ambiental (*Ambient light*)**: este tipo de luz proviene de todas partes en el espacio e ilumina todos los objetos de la misma manera.

![Tipos de luz](assets/light_types.png)

Por lo tanto, para modelar la luz debemos tener en cuenta el tipo de luz, además de su posición y algunos otros parámetros como su color. Por supuesto, también debemos considerar la forma en que los objetos, al recibir el impacto de los rayos de luz, absorben y reflejan la luz.

El algoritmo de sombreado de Phong modelará los efectos de la luz para cada punto de nuestro modelo, es decir, para cada vértice. Por eso se denomina simulación de iluminación local, y es la razón por la que este algoritmo no calculará sombras: simplemente calculará la luz que se debe aplicar a cada vértice sin tener en cuenta si el vértice se encuentra detrás de un objeto que bloquea la luz. Superaremos esta limitación en capítulos posteriores. Pero, gracias a ello, es un algoritmo sencillo y rápido que proporciona muy buenos resultados. Aquí utilizaremos una versión simplificada que no tiene en cuenta los materiales en profundidad.

El algoritmo de Phong considera tres componentes para la iluminación:

* **Luz ambiental**: modela la luz que proviene de todas partes; esto nos servirá para iluminar (con la intensidad requerida) las zonas que no reciben ninguna luz directa, es como una luz de fondo.
* **Reflectancia difusa**: tiene en cuenta que las superficies orientadas hacia la fuente de luz son más brillantes.
* **Reflectancia especular**: modela cómo se refleja la luz en superficies pulidas o metálicas.

Al final, lo que queremos obtener es un factor que, multiplicado por el color asignado a un fragmento, haga que ese color sea más claro o más oscuro dependiendo de la luz que reciba. Llamemos a nuestras componentes $A$ para ambiental, $D$ para difusa y $S$ para especular. Ese factor será la suma de esas componentes:

$$L = A + D + S$$

De hecho, esas componentes son en realidad colores, es decir, las componentes de color que aporta cada componente de luz. Esto se debe a que las componentes de luz no solo proporcionan un grado de intensidad, sino que también pueden modificar el color del modelo. En nuestro *fragment shader*, simplemente tenemos que multiplicar ese color de luz por el color original del fragmento (obtenido de una textura o de un color base).

También podemos asignar diferentes colores para los mismos materiales, que se usarán en las componentes ambiental, difusa y especular. Por lo tanto, estas componentes estarán moduladas por los colores asociados al material. Si el material tiene una textura, simplemente usaremos una única textura para cada una de las componentes.

Así que el color final para un material sin textura será: $L = A * ambientColour + D * diffuseColour + S * specular Colour$.

Y el color final para un material con textura será:

$$L = A * textureColour + D * textureColour + S * textureColour$$

## Normales

Las normales son un elemento clave al trabajar con luces. Definámoslas primero. La normal de un plano es un vector perpendicular a ese plano, que tiene una longitud igual a uno.

![Normales](assets/normals.png)

Como puedes ver en la figura anterior, un plano puede tener dos normales. ¿Cuál deberíamos usar? Las normales en gráficos 3D se utilizan para la iluminación, así que debemos elegir la normal que esté orientada hacia la fuente de luz. En otras palabras, debemos elegir la normal que apunta hacia afuera desde la cara externa de nuestro modelo.

Cuando tenemos un modelo 3D, está compuesto por polígonos, triángulos en nuestro caso. Cada triángulo está compuesto por tres vértices. El vector normal de un triángulo será el vector perpendicular a la superficie del triángulo, que tiene una longitud igual a uno.

Una normal de vértice está asociada a un vértice específico y es la combinación de las normales de los triángulos circundantes (por supuesto, su longitud es igual a uno). Aquí puedes ver los modelos de normales de vértice de una malla 3D (tomado de [Wikipedia](https://en.wikipedia.org/wiki/Vertex_normal#/media/File:Vertex_normals.png))

![Normales de vértice](assets/vertex_normals.png)

## Reflectancia difusa

Hablemos ahora de la reflectancia difusa. Esta modela el hecho de que las superficies orientadas de manera perpendicular a la fuente de luz se ven más brillantes que las superficies donde la luz se recibe con un ángulo más indirecto. Esos objetos reciben más luz; la densidad de luz (llamémoslo así) es mayor.

![Luz difusa](assets/diffuse_light.png)

Pero, ¿cómo calculamos esto? Aquí es donde empezaremos a usar las normales por primera vez. Dibujemos las normales para tres puntos en la figura anterior. Como puedes ver, la normal de cada punto será el vector perpendicular al plano tangente en cada punto. En lugar de dibujar rayos que vienen de la fuente de luz, dibujaremos vectores desde cada punto hacia el punto de luz (es decir, en dirección opuesta).

![Normales y dirección de la luz](assets/diffuse_light_normals.png)

Como puedes ver, la normal asociada a $P1$, llamada $N1$, es paralela al vector que apunta a la fuente de luz, el cual modela el opuesto al rayo de luz ($N1$ se ha dibujado desplazada para que puedas verla, pero es equivalente matemáticamente). $P1$ tiene un ángulo igual a $0$ con el vector que apunta a la fuente de luz. Su superficie es perpendicular a la fuente de luz y $P1$ sería el punto más brillante.

La normal asociada a $P2$, llamada $N2$, tiene un ángulo de alrededor de 30 grados con el vector que apunta a la fuente de luz, por lo que debería ser más oscuro que $P1$. Finalmente, la normal asociada a $P3$, llamada $N3$, también es paralela al vector que apunta a la fuente de luz, pero ambos vectores están en direcciones opuestas. $P3$ tiene un ángulo de 180 grados con el vector que apunta a la fuente de luz, y no debería recibir nada de luz en absoluto.

Así que parece que tenemos un buen enfoque para determinar la intensidad de luz que llega a un punto, y esto está relacionado con el ángulo que forma la normal con un vector que apunta a la fuente de luz. ¿Cómo podemos calcular esto?

Hay una operación matemática que podemos usar: el producto escalar (*dot product*). Esta operación toma dos vectores y produce un número (un escalar) que es positivo si el ángulo entre ellos es agudo, o negativo si el ángulo entre ellos es obtuso. Si ambos vectores están normalizados, es decir, ambos tienen longitud igual a uno, el producto escalar estará entre $-1$ y $1$. El producto escalar será uno si ambos vectores apuntan exactamente en la misma dirección (ángulo $0$); será $0$ si ambos vectores forman un ángulo recto, y será $-1$ si ambos vectores apuntan en direcciones opuestas.

Definamos dos vectores, $v1$ y $v2$, y sea $alpha$ el ángulo entre ellos. El producto escalar se define mediante la siguiente fórmula.

![Producto escalar](assets/dot_product.png)

Si ambos vectores están normalizados, su longitud, su módulo, será igual a uno, por lo que el producto escalar es igual al coseno del ángulo entre ellos. Usaremos esa operación para calcular la componente de reflectancia difusa.

Así que necesitamos calcular el vector que apunta hacia la fuente de luz. ¿Cómo hacemos esto? Tenemos la posición de cada punto (la posición del vértice) y tenemos la posición de la fuente de luz. En primer lugar, ambas coordenadas deben estar en el mismo espacio de coordenadas. Para simplificar, asumamos que ambas están en el espacio de coordenadas del mundo: entonces esas posiciones son las coordenadas de los vectores que apuntan a la posición del vértice ($VP$) y a la fuente de luz ($VS$), como se muestra en la siguiente figura.

![Cálculo de luz difusa I](assets/diffuse_calc_i.png)

Si restamos $VS$ a $VP$ obtenemos el vector que estamos buscando, el cual se llama $L$.

Ahora podemos calcular el producto escalar entre el vector que apunta a la fuente de luz y la normal. Este producto se llama el término de Lambert, en honor a Johann Lambert, quien fue el primero en proponer esa relación para modelar el brillo de una superficie.

Resumamos cómo podemos calcularlo. Definimos las siguientes variables:

* $vPos$: Posición de nuestro vértice en coordenadas del espacio de vista del modelo (*model view space*).
* $lPos$: Posición de la luz en coordenadas del espacio de vista (*view space*).
* $intensity$: Intensidad de la luz (de 0 a 1).
* $lColour$: Color de la luz.
* $normal$: La normal del vértice.

Primero necesitamos calcular el vector que apunta a la fuente de luz desde la posición actual: $toLightDirection = lPos - vPos$. El resultado de esa operación debe normalizarse.

Luego debemos calcular el factor difuso (un escalar): $diffuseFactor = normal \cdot toLightDirection$. Se calcula como el producto escalar entre dos vectores, y como queremos que esté entre $-1$ y $1$ ambos vectores deben estar normalizados. Los colores deben estar entre $0$ y $1$, así que si un valor es menor que $0$ lo estableceremos en 0.

Por último, solo tenemos que modular el color de la luz por el factor difuso y la intensidad de la luz:

$$color = diffuseColour * lColour * diffuseFactor * intensity$$

## Componente especular

Antes de considerar la componente especular, primero debemos examinar cómo se refleja la luz. Cuando la luz incide sobre una superficie, una parte es absorbida y la otra parte es reflejada; si recuerdas tu clase de física, la reflexión es cuando la luz rebota en un objeto.

![Reflexión de la luz](assets/light_reflection.png)

Por supuesto, las superficies no están totalmente pulidas, y si miras a menor distancia verás muchas imperfecciones. Además, tienes muchos rayos de luz (fotones, de hecho) que impactan en esa superficie y se reflejan en un amplio rango de ángulos. Por lo tanto, lo que vemos es como un haz de luz reflejándose desde la superficie. Es decir, la luz se difunde al impactar sobre una superficie, y esa es la componente difusa de la que hemos estado hablando anteriormente.

![Superficie](assets/surface.png)

Pero cuando la luz impacta sobre una superficie pulida, por ejemplo un metal, la luz sufre una menor difusión y la mayor parte se refleja en la dirección opuesta a la que impactó sobre esa superficie.

![Superficie pulida](assets/polished_surface.png)

Esto es lo que modela la componente especular, y depende de las características del material. Respecto a la reflectancia especular, es importante notar que la luz reflejada solo será visible si la cámara está en una posición adecuada, es decir, si se encuentra en la zona hacia donde se emite la luz reflejada.

![Iluminación especular](assets/specular_lightining.png)

Ahora que se ha explicado el mecanismo detrás de la reflexión especular, estamos listos para calcular esa componente. Primero necesitamos un vector que apunte desde la fuente de luz hacia el punto del vértice. Cuando calculábamos la componente difusa calculamos justo lo opuesto, un vector que apunta hacia la fuente de luz, $toLightDirection$, así que calculémoslo como $fromLightDirection = -(toLightDirection)$.

Luego necesitamos calcular la luz reflejada que resulta del impacto de $fromLightDirection$ sobre la superficie teniendo en cuenta su normal. Existe la función de GLSL `reflect` que hace exactamente eso. Así que, $reflectedLight = reflect(fromLightSource, normal)$.

También necesitamos un vector que apunte hacia la cámara; llamémoslo $cameraDirection$, y se calculará como la diferencia entre la posición de la cámara y la posición del vértice: $cameraDirection = cameraPos - vPos$. El vector de posición de la cámara y la posición del vértice deben estar en el mismo sistema de coordenadas y el vector resultante debe normalizarse. La siguiente figura esquematiza las componentes principales que hemos calculado hasta ahora.

![Cálculo de iluminación especular](assets/specular_lightining_calc.png)

Ahora tenemos que calcular la intensidad de luz que vemos, a la que llamaremos $specularFactor$. Esta componente será mayor si los vectores $cameraDirection$ y $reflectedLight$ son paralelos y apuntan en la misma dirección, y tomará su valor mínimo si apuntan en direcciones opuestas. Para calcular esto, el producto escalar vuelve al rescate. Así que $specularFactor = cameraDirection \cdot reflectedLight$. Solo queremos que este valor esté entre $0$ y $1$, por lo que si es menor que $0$ se establecerá en 0.

También debemos tener en cuenta que esta luz debe ser más intensa si la cámara está apuntando al cono de luz reflejada. Esto se logrará elevando $specularFactor$ a un parámetro llamado $specularPower$.

$$specularFactor = specularFactor^{specularPower}$$

Finalmente, debemos modelar la reflectividad del material, que también modulará la intensidad de la luz reflejada. Esto se hará con otro parámetro llamado reflectancia (*reflectance*). Por lo tanto, el color de la componente especular será: $specularColour * lColour * reflectance * specularFactor * intensity$.

## Atenuación

Ahora sabemos cómo calcular las tres componentes que nos servirán para modelar una luz puntual con una luz ambiental. Pero nuestro modelo de luz todavía no está completo, ya que la luz que refleja un objeto es independiente de la distancia a la fuente de luz. Es decir, necesitamos simular la atenuación de la luz.

La atenuación es una función de la distancia y la luz. La intensidad de la luz es inversamente proporcional al cuadrado de la distancia. Ese hecho es fácil de visualizar, ya que la luz propaga su energía a lo largo de la superficie de una esfera con un radio igual a la distancia recorrida por la luz, y la superficie de una esfera es proporcional al cuadrado de su radio. Podemos calcular el factor de atenuación con esta fórmula: $1.0 / (atConstant + atLinear * dist + atExponent * dist^{2})$.

Para simular la atenuación simplemente tenemos que multiplicar ese factor de atenuación por el color final.

## Luz direccional

La iluminación direccional incide sobre todos los objetos mediante rayos paralelos que provienen todos de la misma dirección. Modela fuentes de luz que están muy lejos pero tienen una alta intensidad, como el Sol.

![Luz direccional](assets/directional_light.png)

Otra característica de la luz direccional es que no se ve afectada por la atenuación. Piensa de nuevo en la luz solar: todos los objetos que reciben rayos de luz se iluminan con la misma intensidad, ya que la distancia desde el sol es tan enorme que la posición de los objetos es irrelevante. De hecho, las luces direccionales se modelan como fuentes de luz situadas en el infinito; si se vieran afectadas por la atenuación no tendrían ningún efecto sobre ningún objeto (su aporte de color sería igual a $0$).

Además de eso, la luz direccional también se compone de una componente difusa y una especular. Las únicas diferencias con las luces puntuales son que no tiene una posición sino una dirección y que no se ve afectada por la atenuación. Volvamos al atributo de dirección de la luz direccional e imaginemos que estamos modelando el movimiento del sol a través de nuestro mundo 3D. Si asumimos que el norte está situado hacia el eje z creciente, la siguiente imagen muestra la dirección hacia la fuente de luz al amanecer, al mediodía y al atardecer.

![El sol como luz direccional](assets/sun_directional_light.png)

## Luz focal (*Spot Light*)

Ahora implementaremos luces focales, que son muy similares a las luces puntuales pero cuya luz emitida queda restringida a un cono 3D. Modela la luz que sale de focos o de cualquier otra fuente luminosa que no emite en todas direcciones. Una luz focal tiene los mismos atributos que una luz puntual, pero añade dos nuevos parámetros: el ángulo del cono y la dirección del cono.

![Luz focal](assets/spot_light.png)

La contribución de la luz focal se calcula de la misma manera que una luz puntual con algunas excepciones. Los puntos para los cuales el vector que apunta desde la posición del vértice hacia la fuente de luz no está contenido dentro del cono de luz no se ven afectados por la luz puntual.

![Luz focal II](assets/spot_light_ii.png)

¿Cómo calculamos si está dentro del cono de luz o no? Necesitamos realizar de nuevo un producto escalar entre el vector que apunta desde la fuente de luz y el vector de dirección del cono (ambos normalizados).

![Cálculo de luz focal](assets/spot_light_calc.png)

El producto escalar entre los vectores $L$ y $C$ es igual a: $\vec{L}\cdot\vec{C}=|\vec{L}|\cdot|\vec{C}|\cdot Cos(\alpha)$. Si en nuestra definición de luz focal almacenamos el coseno del ángulo de corte (*cutoff angle*), si el producto escalar es mayor que ese valor sabremos que está dentro del cono de luz (recuerda la gráfica del coseno: cuando el ángulo $α$ es $0$, el coseno será $1$; cuanto menor sea el ángulo, mayor será el coseno).

La segunda diferencia es que los puntos que están alejados del vector del cono recibirán menos luz, es decir, la atenuación será mayor. Hay varias formas de calcular esto; elegiremos un enfoque sencillo multiplicando la atenuación por el siguiente factor:

$$1 - (1-Cos(\alpha))/(1-Cos(cutOffAngle)$$

(En nuestros *fragment shaders* no tendremos el ángulo sino el coseno del ángulo de corte. Puedes comprobar que la fórmula anterior produce valores de 0 a 1: 0 cuando el ángulo es igual al ángulo de corte y 1 cuando el ángulo es 0).

## Implementación de las clases de luz

Comencemos primero creando un conjunto de clases para modelar los diferentes tipos de luces. Empezaremos con la clase que modela las luces puntuales:

```kotlin
package org.lwjglb.engine.scene.lights

import org.joml.Vector3f

class PointLight(
    var color: Vector3f,
    var position: Vector3f,
    var intensity: Float
) {
    var attenuation: Attenuation = Attenuation(0f, 0f, 1f)

    fun setColor(r: Float, g: Float, b: Float) {
        color.set(r, g, b)
    }

    fun setPosition(x: Float, y: Float, z: Float) {
        position.set(x, y, z)
    }

    class Attenuation(
        var constant: Float,
        var linear: Float,
        var exponent: Float
    )
}
```

Como puedes ver, una luz puntual se define por un color, una intensidad, una posición y un modelo de atenuación.

Las luces ambientales se definen únicamente por un color y una intensidad:

```kotlin
package org.lwjglb.engine.scene.lights

import org.joml.Vector3f

class AmbientLight(
    var intensity: Float,
    var color: Vector3f
) {
    constructor() : this(1.0f, Vector3f(1.0f, 1.0f, 1.0f))

    fun setColor(r: Float, g: Float, b: Float) {
        color.set(r, g, b)
    }
}
```

Las luces direccionales se definen así:

```kotlin
package org.lwjglb.engine.scene.lights

import org.joml.Vector3f

class DirLight(
    var color: Vector3f,
    var direction: Vector3f,
    var intensity: Float
) {
    fun setColor(r: Float, g: Float, b: Float) {
        color.set(r, g, b)
    }

    fun setPosition(x: Float, y: Float, z: Float) {
        direction.set(x, y, z)
    }
}
```

Por último, los focos (spot lights) solo incluyen una referencia a una luz puntual junto con los parámetros del cono de luz:

```kotlin
package org.lwjglb.engine.scene.lights

import org.joml.Vector3f

class SpotLight(
    var pointLight: PointLight,
    var coneDirection: Vector3f,
    cutOffAngle: Float
) {
    var cutOff: Float = 0f
        private set

    var cutOffAngle: Float = cutOffAngle
        set(value) {
            field = value
            cutOff = Math.cos(Math.toRadians(value.toDouble())).toFloat()
        }

    init {
        this.cutOffAngle = cutOffAngle
    }

    fun setConeDirection(x: Float, y: Float, z: Float) {
        coneDirection.set(x, y, z)
    }
}
```

Todas las luces se almacenarán en la clase `Scene`; para ello crearemos una nueva clase llamada `SceneLights` que guardará referencias a todos los tipos de luces (ten en cuenta que solo necesitamos una instancia de luz ambiental y una de luz direccional):

```kotlin
package org.lwjglb.engine.scene.lights

import org.joml.Vector3f

class SceneLights {

    var ambientLight: AmbientLight = AmbientLight()
    var dirLight: DirLight = DirLight(Vector3f(1f, 1f, 1f), Vector3f(0f, 1f, 0f), 1.0f)
    var pointLights: MutableList<PointLight> = mutableListOf()
    var spotLights: MutableList<SpotLight> = mutableListOf()
}
```

Tendremos una referencia a `SceneLights` en la clase `Scene`:

```kotlin
class Scene {
    ...
    var sceneLights: SceneLights? = null
    ...
}
```

## Modificación de la carga de modelos

Necesitamos modificar la clase `ModelLoader` para:

* Obtener más propiedades del material, en particular, el color ambiental, el color especular y el factor de brillo (shininess).
* Cargar los datos de normales para cada malla.

Para obtener más propiedades del material, debemos modificar el método `processMaterial`:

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
            val material = Material()
            MemoryStack.stackPush().use { stack ->
                val color = AIColor4D.create()

                var result = aiGetMaterialColor(
                    aiMaterial, AI_MATKEY_COLOR_AMBIENT, aiTextureType_NONE, 0,
                    color
                )
                if (result == aiReturn_SUCCESS) {
                    material.ambientColor = Vector4f(color.r(), color.g(), color.b(), color.a())
                }

                result = aiGetMaterialColor(
                    aiMaterial, AI_MATKEY_COLOR_DIFFUSE, aiTextureType_NONE, 0,
                    color
                )
                if (result == aiReturn_SUCCESS) {
                    material.diffuseColor = Vector4f(color.r(), color.g(), color.b(), color.a())
                }

                result = aiGetMaterialColor(
                    aiMaterial, AI_MATKEY_COLOR_SPECULAR, aiTextureType_NONE, 0,
                    color
                )
                if (result == aiReturn_SUCCESS) {
                    material.specularColor = Vector4f(color.r(), color.g(), color.b(), color.a())
                }

                var reflectance = 0.0f
                val shininessFactor = floatArrayOf(0.0f)
                val pMax = intArrayOf(1)
                result = aiGetMaterialFloatArray(
                    aiMaterial,
                    AI_MATKEY_SHININESS_STRENGTH,
                    aiTextureType_NONE,
                    0,
                    shininessFactor,
                    pMax
                )
                if (result != aiReturn_SUCCESS) {
                    reflectance = shininessFactor[0]
                }
                material.reflectance = reflectance

                val aiTexturePath = AIString.calloc(stack)
                aiGetMaterialTexture(
                    aiMaterial, aiTextureType_DIFFUSE, 0, aiTexturePath, null as IntBuffer?,
                    null, null, null, null, null
                )
                val texturePath = aiTexturePath.dataString()
                if (texturePath != null && texturePath.isNotEmpty()) {
                    val path = modelDir + File.separator + File(texturePath).name
                    material.texturePath = path
                    textureCache.createTexture(path)
                    material.diffuseColor = Material.DEFAULT_COLOR
                }

                return material
            }
        }
        ...
    }
}
```

Como puedes ver, obtenemos el color ambiental del material mediante la propiedad `AI_MATKEY_COLOR_AMBIENT`. El color especular se obtiene usando la propiedad `AI_MATKEY_COLOR_SPECULAR`. El brillo (shininess) se consulta mediante el indicador `AI_MATKEY_SHININESS_STRENGTH`.

Para cargar las normales, necesitamos crear un nuevo método llamado `processNormals` e invocarlo en el método `processMesh`.

```kotlin
class ModelLoader {
    ...
    companion object {
        ...
        private fun processMesh(aiMesh: AIMesh): Mesh {
            val vertices = processVertices(aiMesh)
            val normals = processNormals(aiMesh)
            var textCoords = processTextCoords(aiMesh)
            val indices = processIndices(aiMesh)

            // Es posible que las coordenadas de textura no se hayan rellenado. Necesitamos al menos los espacios vacíos
            if (textCoords.isEmpty()) {
                val numElements = (vertices.size / 3) * 2
                textCoords = FloatArray(numElements)
            }

            return Mesh(vertices, normals, textCoords, indices)
        }

        private fun processNormals(aiMesh: AIMesh): FloatArray {
            val buffer = aiMesh.mNormals()!!
            val data = FloatArray(buffer.remaining() * 3)
            var pos = 0
            while (buffer.remaining() > 0) {
                val normal = buffer.get()
                data[pos++] = normal.x()
                data[pos++] = normal.y()
                data[pos++] = normal.z()
            }
            return data
        }
        ...
    }
}
```

Como puedes ver, también debemos modificar las clases `Material` y `Mesh` para almacenar la nueva información. Los cambios en la clase `Material` son los siguientes:

```kotlin
class Material {
    ...
    var ambientColor: Vector4f
    ...
    var reflectance: Float = 0f
    var specularColor: Vector4f
    ...
    init {
        ...
        ambientColor = DEFAULT_COLOR
        specularColor = DEFAULT_COLOR
        ...
    }
    ...
}
```

La clase `Mesh` ahora acepta un nuevo arreglo de flotantes para los datos de normales y, por lo tanto, crea un nuevo VBO para ellos:

```kotlin
class Mesh(positions: FloatArray, normals: FloatArray, textCoords: FloatArray, indices: IntArray) {
    ...
    init {
        ...
        // VBO de normales
        vboId = glGenBuffers()
        vboIdList.add(vboId)
        val normalsBuffer = MemoryUtil.memCallocFloat(normals.size)
        normalsBuffer.put(0, normals)
        glBindBuffer(GL_ARRAY_BUFFER, vboId)
        glBufferData(GL_ARRAY_BUFFER, normalsBuffer, GL_STATIC_DRAW)
        glEnableVertexAttribArray(1)
        glVertexAttribPointer(1, 3, GL_FLOAT, false, 0, 0)

        // VBO de coordenadas de textura
        ...
        glEnableVertexAttribArray(2)
        glVertexAttribPointer(2, 2, GL_FLOAT, false, 0, 0)

        // VBO de índices
        ...
        MemoryUtil.memFree(normalsBuffer)
        ...
    }
    ...
}
```

## Renderizado con luces

Ahora es momento de utilizar las luces durante el renderizado; empecemos por los *shaders*, en particular por el *vertex shader* (`scene.vert`):

```glsl
#version 330

layout (location=0) in vec3 position;
layout (location=1) in vec3 normal;
layout (location=2) in vec2 texCoord;

out vec3 outPosition;
out vec3 outNormal;
out vec2 outTextCoord;

uniform mat4 projectionMatrix;
uniform mat4 viewMatrix;
uniform mat4 modelMatrix;

void main()
{
    mat4 modelViewMatrix = viewMatrix * modelMatrix;
    vec4 mvPosition =  modelViewMatrix * vec4(position, 1.0);
    gl_Position = projectionMatrix * mvPosition;
    outPosition = mvPosition.xyz;
    outNormal = normalize(modelViewMatrix * vec4(normal, 0.0)).xyz;
    outTextCoord = texCoord;
}
```

Como puedes ver, ahora tenemos los datos de las normales como otro atributo de entrada y simplemente pasamos esos datos al *fragment shader*. Antes de continuar con el *fragment shader*, hay un concepto muy importante que debe destacarse. En el código anterior puedes ver que `mvVertexNormal`, la variable que contiene la normal del vértice, se transforma a coordenadas del espacio modelo-vista. Esto se hace multiplicando `normal` por `modelViewMatrix`, al igual que con la posición del vértice. Pero hay una sutil diferencia: la componente `w` de esa normal del vértice se establece en `0` antes de multiplicarla por la matriz: `vec4(vertexNormal, 0.0)`. ¿Por qué hacemos esto? Porque queremos que la normal se rote y escale, pero no queremos que se traslade; solo nos interesa su dirección y no su posición. Esto se logra estableciendo su componente `w` en `0` y es una de las ventajas de usar coordenadas homogéneas: al fijar la componente `w`, podemos controlar qué transformaciones se aplican. Puedes hacer la multiplicación de matrices a mano para ver por qué ocurre esto.

Los cambios en el *fragment shader* `scene.frag` son más complejos; vayamos paso a paso:

```glsl
#version 330

const int MAX_POINT_LIGHTS = 5;
const int MAX_SPOT_LIGHTS = 5;
const float SPECULAR_POWER = 10;

in vec3 outPosition;
in vec3 outNormal;
in vec2 outTextCoord;

out vec4 fragColor;
...
```

Primero, definimos algunas constantes para el número máximo de luces puntuales y luces focales que soportaremos. Necesitamos esto porque los datos de esas luces se pasarán como un arreglo de *uniforms*, que deben tener un tamaño bien definido en tiempo de compilación. También puedes ver que recibimos los datos de las normales desde el *vertex shader*. Después, definimos las estructuras que modelarán los datos de las luces:

```glsl
...
struct Attenuation
{
    float constant;
    float linear;
    float exponent;
};
struct Material
{
    vec4 ambient;
    vec4 diffuse;
    vec4 specular;
    float reflectance;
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
...
```

Después de eso, definimos nuevos *uniforms* para los datos de las luces:

```glsl
...
uniform sampler2D txtSampler;
uniform Material material;
uniform AmbientLight ambientLight;
uniform PointLight pointLights[MAX_POINT_LIGHTS];
uniform SpotLight spotLights[MAX_SPOT_LIGHTS];
uniform DirLight dirLight
...
```

Ahora definiremos algunas funciones para calcular el efecto de cada tipo de luz, empezando por la luz ambiental:

```glsl
...
vec4 calcAmbient(AmbientLight ambientLight, vec4 ambient) {
    return vec4(ambientLight.factor * ambientLight.color, 1) * ambient;
}
...
```

Como puedes ver, simplemente modulamos el color de la luz ambiental mediante un factor que se aplica al color ambiental del material. Ahora definiremos una función que determinará cómo se calcula el color de la luz para todos los tipos de luces:

```glsl
...
vec4 calcLightColor(vec4 diffuse, vec4 specular, vec3 lightColor, float light_intensity, vec3 position, vec3 to_light_dir, vec3 normal) {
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
    specColor = specular * light_intensity  * specularFactor * material.reflectance * vec4(lightColor, 1.0);

    return (diffuseColor + specColor);
}
...
```

El código anterior es relativamente sencillo: simplemente calcula un color para la componente difusa, otro para la componente especular y los modula según la atenuación sufrida por la luz en su recorrido hasta el vértice que estamos procesando. Ahora podemos definir las funciones que se llamarán para cada tipo de luz; empezaremos con la luz puntual:

```glsl
...
vec4 calcPointLight(vec4 diffuse, vec4 specular, PointLight light, vec3 position, vec3 normal) {
    vec3 light_direction = light.position - position;
    vec3 to_light_dir  = normalize(light_direction);
    vec4 light_color = calcLightColor(diffuse, specular, light.color, light.intensity, position, to_light_dir, normal);

    // Aplicar atenuación
    float distance = length(light_direction);
    float attenuationInv = light.att.constant + light.att.linear * distance +
    light.att.exponent * distance * distance;
    return light_color / attenuationInv;
}
...
```

Como puedes ver, simplemente calculamos la dirección hacia la luz (como una normal) y usamos esa información para calcular el color de la luz, utilizando los colores difuso y especular del material, el color de la luz, su intensidad, posición, su dirección y la dirección de la normal. Después, aplicamos la atenuación. La función para las luces focales es la siguiente:

```glsl
...
vec4 calcSpotLight(vec4 diffuse, vec4 specular, SpotLight light, vec3 position, vec3 normal) {
    vec3 light_direction = light.pl.position - position;
    vec3 to_light_dir  = normalize(light_direction);
    vec3 from_light_dir  = -to_light_dir;
    float spot_alfa = dot(from_light_dir, normalize(light.conedir));

    vec4 color = vec4(0, 0, 0, 0);

    if (spot_alfa > light.cutoff)
    {
        color = calcPointLight(diffuse, specular, light.pl, position, normal);
        color *= (1.0 - (1.0 - spot_alfa)/(1.0 - light.cutoff));
    }
    return color;
}
...
```

El procedimiento es similar al de las luces puntuales, con la excepción de que debemos comprobar si estamos dentro del cono de luz o no. Dentro del cono de luz también debemos aplicar cierta atenuación, tal como se explicó anteriormente. Por último, la función para la luz direccional se define a continuación:

```glsl
...
vec4 calcDirLight(vec4 diffuse, vec4 specular, DirLight light, vec3 position, vec3 normal) {
    return calcLightColor(diffuse, specular, light.color, light.intensity, position, normalize(light.direction), normal);
}
...
```

En este caso, ya tenemos la dirección hacia la luz y, dado que no hay atenuación, no necesitamos considerar la posición de la luz. Finalmente, en el método `main` simplemente iteramos sobre los distintos tipos de luces que contribuirán a la componente difusa-especular del color final del fragmento:

```glsl
...
void main() {
    vec4 text_color = texture(txtSampler, outTextCoord);
    vec4 ambient = calcAmbient(ambientLight, text_color + material.ambient);
    vec4 diffuse = text_color + material.diffuse;
    vec4 specular = text_color + material.specular;

    vec4 diffuseSpecularComp = calcDirLight(diffuse, specular, dirLight, outPosition, outNormal);

    for (int i=0; i<MAX_POINT_LIGHTS; i++) {
        if (pointLights[i].intensity > 0) {
            diffuseSpecularComp += calcPointLight(diffuse, specular, pointLights[i], outPosition, outNormal);
        }
    }

    for (int i=0; i<MAX_SPOT_LIGHTS; i++) {
        if (spotLights[i].pl.intensity > 0) {
            diffuseSpecularComp += calcSpotLight(diffuse, specular, spotLights[i], outPosition, outNormal);
        }
    }
    fragColor = ambient + diffuseSpecularComp;
}
```

Ahora es turno de examinar cómo vamos a modificar la clase `SceneRender` para incluir las luces en el proceso de renderizado. El primer paso es crear los nuevos *uniforms*:

```kotlin
class SceneRender {

    companion object {
        private const val MAX_POINT_LIGHTS = 5
        private const val MAX_SPOT_LIGHTS = 5
    }
    ...
    private fun createUniforms() {
        ...
        uniformsMap.createUniform("material.ambient")
        uniformsMap.createUniform("material.diffuse")
        uniformsMap.createUniform("material.specular")
        uniformsMap.createUniform("material.reflectance")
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
    }
    ...
}
```

Cuando usamos arreglos necesitamos crear un *uniform* para cada elemento de la lista. Así, por ejemplo, para el arreglo $pointLights$ debemos crear un *uniform* llamado `pointLights[0]`, `pointLights[1]`, etc. Y, por supuesto, esto también se traslada a los atributos de la estructura, de modo que tendremos `pointLights[0].color`, `pointLights[1].color`, etc.

Crearemos un nuevo método que actualizará los *uniforms* de las luces en cada llamada de renderizado, el cual se llamará `updateLights` y se define así:

```kotlin
class SceneRender {
    ...
    private fun updateLights(scene: Scene) {
        val viewMatrix = scene.camera.viewMatrix

        val sceneLights = scene.sceneLights
        val ambientLight = sceneLights.ambientLight
        uniformsMap.setUniform("ambientLight.factor", ambientLight.intensity)
        uniformsMap.setUniform("ambientLight.color", ambientLight.color)

        val dirLight = sceneLights.dirLight
        val auxDir = Vector4f(dirLight.direction, 0.0f)
        auxDir.mul(viewMatrix)
        val dir = Vector3f(auxDir.x, auxDir.y, auxDir.z)
        uniformsMap.setUniform("dirLight.color", dirLight.color)
        uniformsMap.setUniform("dirLight.direction", dir)
        uniformsMap.setUniform("dirLight.intensity", dirLight.intensity)

        val pointLights = sceneLights.pointLights
        val numPointLights = pointLights.size
        var pointLight: PointLight?
        for (i in 0 until MAX_POINT_LIGHTS) {
            pointLight = if (i < numPointLights) {
                pointLights[i]
            } else {
                null
            }
            val name = "pointLights[$i]"
            updatePointLight(pointLight, name, viewMatrix)
        }

        val spotLights = sceneLights.spotLights
        val numSpotLights = spotLights.size
        var spotLight: SpotLight?
        for (i in 0 until MAX_SPOT_LIGHTS) {
            spotLight = if (i < numSpotLights) {
                spotLights[i]
            } else {
                null
            }
            val name = "spotLights[$i]"
            updateSpotLight(spotLight, name, viewMatrix)
        }
    }
    ...
}
```

El código es muy directo: empezamos configurando los *uniforms* de la luz ambiental y de la luz direccional, y después iteramos sobre las luces puntuales y focales, que cuentan con métodos dedicados para establecer los *uniforms* de cada uno de los elementos del arreglo:

```kotlin
class SceneRender {
    ...
    private fun updatePointLight(pointLight: PointLight?, prefix: String, viewMatrix: Matrix4f) {
        val aux = Vector4f()
        val lightPosition = Vector3f()
        val color = Vector3f()
        var intensity = 0.0f
        var constant = 0.0f
        var linear = 0.0f
        var exponent = 0.0f
        if (pointLight != null) {
            aux.set(pointLight.position, 1.0f)
            aux.mul(viewMatrix)
            lightPosition.set(aux.x, aux.y, aux.z)
            color.set(pointLight.color)
            intensity = pointLight.intensity
            val attenuation = pointLight.attenuation
            constant = attenuation.constant
            linear = attenuation.linear
            exponent = attenuation.exponent
        }
        uniformsMap.setUniform("$prefix.position", lightPosition)
        uniformsMap.setUniform("$prefix.color", color)
        uniformsMap.setUniform("$prefix.intensity", intensity)
        uniformsMap.setUniform("$prefix.att.constant", constant)
        uniformsMap.setUniform("$prefix.att.linear", linear)
        uniformsMap.setUniform("$prefix.att.exponent", exponent)
    }

    private fun updateSpotLight(spotLight: SpotLight?, prefix: String, viewMatrix: Matrix4f) {
        var pointLight: PointLight? = null
        val coneDirection = Vector3f()
        var cutoff = 0.0f
        if (spotLight != null) {
            val auxDir = Vector4f(spotLight.coneDirection, 0.0f)
            auxDir.mul(viewMatrix)
            coneDirection.set(auxDir.x, auxDir.y, auxDir.z)
            cutoff = spotLight.cutOff
            pointLight = spotLight.pointLight
        }

        uniformsMap.setUniform("$prefix.conedir", coneDirection)
        uniformsMap.setUniform("$prefix.cutoff", cutoff)
        updatePointLight(pointLight, "$prefix.pl", viewMatrix)
    }
    ...
}
```

Como hemos dicho, estas coordenadas de las luces deben estar en el espacio de vista. Por lo general, definiremos las coordenadas de las luces en coordenadas del espacio del mundo, por lo que debemos multiplicarlas por la matriz de vista para poder usarlas en nuestro *shader*. Esto también se aplica a la dirección del cono para las luces focales. Finalmente, debemos actualizar el método `render` para invocar el método `updateLights` y también configurar correctamente los nuevos elementos de los materiales del modelo:

```kotlin
class SceneRender {
    ...
    fun render(scene: Scene) {
        ...
        updateLights(scene)
        ...
        for (model in models) {
            val entities = model.entitiesList

            for (material in model.materialList) {
                uniformsMap.setUniform("material.ambient", material.ambientColor)
                uniformsMap.setUniform("material.diffuse", material.diffuseColor)
                uniformsMap.setUniform("material.specular", material.specularColor)
                uniformsMap.setUniform("material.reflectance", material.reflectance)
                ...
            }
        }
        ...
    }
    ...
}
```

También debemos añadir un par de métodos a la clase `UniformsMap` para establecer valores de flotantes y vectores 3D en los *uniforms*:

```kotlin
class UniformsMap {
    ...
    fun setUniform(uniformName: String, value: Float) {
        glUniform1f(getUniformLocation(uniformName), value)
    }

    fun setUniform(uniformName: String, value: Vector3f) {
        glUniform3f(getUniformLocation(uniformName), value.x, value.y, value.z)
    }
    ...
}
```

## Controles de luz

El último paso consiste en usar las luces en la clase `Main`. Pero, antes de eso, crearemos una GUI usando ImGui para proporcionar algunos elementos que permitan controlar los parámetros de las luces. Haremos esto en una nueva clase llamada `LightControls`. El código es bastante extenso, pero es muy sencillo de entender: solo necesitamos definir un conjunto de atributos para obtener los valores de los controles de la GUI y un método para dibujar los paneles y widgets necesarios.

```kotlin
package org.lwjglb.game

import imgui.*
import imgui.flag.ImGuiCond
import org.joml.*
import org.lwjglb.engine.*
import org.lwjglb.engine.scene.Scene
import org.lwjglb.engine.scene.lights.*

class LightControls(scene: Scene) : IGuiInstance {

    private val ambientColor: FloatArray
    private val ambientFactor: FloatArray
    private val dirConeX: FloatArray
    private val dirConeY: FloatArray
    private val dirConeZ: FloatArray
    private val dirLightColor: FloatArray
    private val dirLightIntensity: FloatArray
    private val dirLightX: FloatArray
    private val dirLightY: FloatArray
    private val dirLightZ: FloatArray
    private val pointLightColor: FloatArray
    private val pointLightIntensity: FloatArray
    private val pointLightX: FloatArray
    private val pointLightY: FloatArray
    private val pointLightZ: FloatArray
    private val spotLightColor: FloatArray
    private val spotLightCutoff: FloatArray
    private val spotLightIntensity: FloatArray
    private val spotLightX: FloatArray
    private val spotLightY: FloatArray
    private val spotLightZ: FloatArray

    init {
        val sceneLights = scene.sceneLights
        val ambientLight = sceneLights.ambientLight
        var color = ambientLight.color

        ambientFactor = floatArrayOf(ambientLight.intensity)
        ambientColor = floatArrayOf(color.x, color.y, color.z)

        var pointLight = sceneLights.pointLights[0]
        color = pointLight.color
        var pos = pointLight.position
        pointLightColor = floatArrayOf(color.x, color.y, color.z)
        pointLightX = floatArrayOf(pos.x)
        pointLightY = floatArrayOf(pos.y)
        pointLightZ = floatArrayOf(pos.z)
        pointLightIntensity = floatArrayOf(pointLight.intensity)

        val spotLight = sceneLights.spotLights[0]
        pointLight = spotLight.pointLight
        color = pointLight.color
        pos = pointLight.position
        spotLightColor = floatArrayOf(color.x, color.y, color.z)
        spotLightX = floatArrayOf(pos.x)
        spotLightY = floatArrayOf(pos.y)
        spotLightZ = floatArrayOf(pos.z)
        spotLightIntensity = floatArrayOf(pointLight.intensity)
        spotLightCutoff = floatArrayOf(spotLight.cutOffAngle)
        val coneDir = spotLight.coneDirection
        dirConeX = floatArrayOf(coneDir.x)
        dirConeY = floatArrayOf(coneDir.y)
        dirConeZ = floatArrayOf(coneDir.z)

        val dirLight = sceneLights.dirLight
        color = dirLight.color
        pos = dirLight.direction
        dirLightColor = floatArrayOf(color.x, color.y, color.z)
        dirLightX = floatArrayOf(pos.x)
        dirLightY = floatArrayOf(pos.y)
        dirLightZ = floatArrayOf(pos.z)
        dirLightIntensity = floatArrayOf(dirLight.intensity)
    }

    override fun drawGui() {
        ImGui.newFrame()
        ImGui.setNextWindowPos(0f, 0f, ImGuiCond.Always)
        ImGui.setNextWindowSize(450f, 400f)

        ImGui.begin("Lights controls")
        if (ImGui.collapsingHeader("Ambient Light")) {
            ImGui.sliderFloat("Ambient factor", ambientFactor, 0.0f, 1.0f, "%.2f")
            ImGui.colorEdit3("Ambient color", ambientColor)
        }

        if (ImGui.collapsingHeader("Point Light")) {
            ImGui.sliderFloat("Point Light - x", pointLightX, -10.0f, 10.0f, "%.2f")
            ImGui.sliderFloat("Point Light - y", pointLightY, -10.0f, 10.0f, "%.2f")
            ImGui.sliderFloat("Point Light - z", pointLightZ, -10.0f, 10.0f, "%.2f")
            ImGui.colorEdit3("Point Light color", pointLightColor)
            ImGui.sliderFloat("Point Light Intensity", pointLightIntensity, 0.0f, 1.0f, "%.2f")
        }

        if (ImGui.collapsingHeader("Spot Light")) {
            ImGui.sliderFloat("Spot Light - x", spotLightX, -10.0f, 10.0f, "%.2f")
            ImGui.sliderFloat("Spot Light - y", spotLightY, -10.0f, 10.0f, "%.2f")
            ImGui.sliderFloat("Spot Light - z", spotLightZ, -10.0f, 10.0f, "%.2f")
            ImGui.colorEdit3("Spot Light color", spotLightColor)
            ImGui.sliderFloat("Spot Light Intensity", spotLightIntensity, 0.0f, 1.0f, "%.2f")
            ImGui.separator()
            ImGui.sliderFloat("Spot Light cutoff", spotLightCutoff, 0.0f, 360.0f, "%2.f")
            ImGui.sliderFloat("Dir cone - x", dirConeX, -1.0f, 1.0f, "%.2f")
            ImGui.sliderFloat("Dir cone - y", dirConeY, -1.0f, 1.0f, "%.2f")
            ImGui.sliderFloat("Dir cone - z", dirConeZ, -1.0f, 1.0f, "%.2f")
        }

        if (ImGui.collapsingHeader("Dir Light")) {
            ImGui.sliderFloat("Dir Light - x", dirLightX, -1.0f, 1.0f, "%.2f")
            ImGui.sliderFloat("Dir Light - y", dirLightY, -1.0f, 1.0f, "%.2f")
            ImGui.sliderFloat("Dir Light - z", dirLightZ, -1.0f, 1.0f, "%.2f")
            ImGui.colorEdit3("Dir Light color", dirLightColor)
            ImGui.sliderFloat("Dir Light Intensity", dirLightIntensity, 0.0f, 1.0f, "%.2f")
        }

        ImGui.end()
        ImGui.endFrame()
        ImGui.render()
    }
    ...
}
```

Por último, necesitamos un método para gestionar la entrada de la GUI, donde actualizamos ImGui según el estado del ratón y comprobamos si la entrada ha sido consumida por los controles de la GUI. Si es así, simplemente rellenamos los atributos de la clase de acuerdo con la entrada del usuario:

```kotlin
class LightControls(scene: Scene) : IGuiInstance {
    ...
    override fun handleGuiInput(scene: Scene, window: Window): Boolean {
        val imGuiIO = ImGui.getIO()
        val mouseInput = window.mouseInput
        val mousePos = mouseInput.currentPos
        imGuiIO.addMousePosEvent(mousePos.x, mousePos.y)
        imGuiIO.addMouseButtonEvent(0, mouseInput.isLeftButtonPressed)
        imGuiIO.addMouseButtonEvent(1, mouseInput.isRightButtonPressed)

        val consumed = imGuiIO.wantCaptureMouse || imGuiIO.wantCaptureKeyboard
        if (consumed) {
            val sceneLights = scene.sceneLights
            val ambientLight = sceneLights.ambientLight
            ambientLight.intensity = ambientFactor[0]
            ambientLight.setColor(ambientColor[0], ambientColor[1], ambientColor[2])

            var pointLight = sceneLights.pointLights[0]
            pointLight.setPosition(pointLightX[0], pointLightY[0], pointLightZ[0])
            pointLight.setColor(pointLightColor[0], pointLightColor[1], pointLightColor[2])
            pointLight.intensity = pointLightIntensity[0]

            val spotLight = sceneLights.spotLights[0]
            pointLight = spotLight.pointLight
            pointLight.setPosition(spotLightX[0], spotLightY[0], spotLightZ[0])
            pointLight.setColor(spotLightColor[0], spotLightColor[1], spotLightColor[2])
            pointLight.intensity = spotLightIntensity[0]
            spotLight.cutOffAngle = spotLightCutoff[0]
            spotLight.setConeDirection(dirConeX[0], dirConeY[0], dirConeZ[0])

            val dirLight = sceneLights.dirLight
            dirLight.setPosition(dirLightX[0], dirLightY[0], dirLightZ[0])
            dirLight.setColor(dirLightColor[0], dirLightColor[1], dirLightColor[2])
            dirLight.intensity = dirLightIntensity[0]
        }
        return consumed
    }
}
```

El último paso es actualizar la clase `Main` para crear las luces y eliminar los métodos `drawGui` y `handleGuiInput` anteriores (ahora gestionamos eso en la clase `LightControls`):

```kotlin
class Main : IAppLogic {
    ...
    private lateinit var lightControls: LightControls
    ...
    override fun init(window: Window, scene: Scene, render: Render) {
        val cubeModel = ModelLoader.loadModel(
            "cube-model",
            "resources/models/cube/cube.obj",
            scene.textureCache
        )
        scene.addModel(cubeModel)

        cubeEntity = Entity("cube-entity", cubeModel.id)
        cubeEntity.setPosition(0f, 0f, -2f)
        cubeEntity.updateModelMatrix()
        scene.addEntity(cubeEntity)

        val sceneLights = SceneLights()
        sceneLights.ambientLight.intensity = 0.3f
        scene.sceneLights = sceneLights
        sceneLights.pointLights.add(
            PointLight(
                Vector3f(1f, 1f, 1f),
                Vector3f(0f, 0f, -1.4f),
                1.0f
            )
        )

        val coneDir = Vector3f(0f, 0f, -1f)
        sceneLights.spotLights.add(
            SpotLight(
                PointLight(Vector3f(1f, 1f, 1f), Vector3f(0f, 0f, -1.4f), 0.0f),
                coneDir,
                140.0f
            )
        )

        lightControls = LightControls(scene)
        scene.guiInstance = lightControls
    }
    ...
    override fun update(window: Window, scene: Scene, diffTimeMillis: Long) {
        // Aquí no hay nada que hacer
    }
}

fun main() {
    ...
    val gameEng = Engine("chapter-11", Window.WindowOptions(), main)
    ...
}
```

Al final podrás ver algo similar a esto.

![controles\_de\_luz](assets/light_controls.png)

[Siguiente capítulo](../chapter-12/chapter-12.md)

---

> **Atribución y licencia:** Basado en *3D Game Development with LWJGL 3* de **Antonio Hernández Bejarano** ([capítulo original](https://ahbejarano.gitbook.io/lwjglgamedev/chapter-11) · [código Java original](https://github.com/lwjglgamedev/lwjglbook/tree/main/chapter-11)). Traducido al español y adaptado a Kotlin. Texto e imágenes bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); fragmentos de código bajo [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0). Consulta [LICENSE.md](LICENSE.md).
