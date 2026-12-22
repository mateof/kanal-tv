# Ajustes

Referencia de todos los ajustes, en el orden en que aparecen en la aplicación.

## Idioma

![Idioma](img/ajustes-idioma.png)

Kanal está disponible en **galego, castellano e inglés**.

- **Automático** (valor por defecto) adopta el idioma del aparato.
- Si ese idioma no está traducido, la interfaz se muestra en galego.
- El cambio se aplica de inmediato y se conserva entre sesiones.

Los formatos de fecha siguen el idioma seleccionado en la aplicación, no el del sistema.

### Tema

En la misma sección, **Idioma y apariencia**, se elige la paleta de colores de toda la
aplicación: **Océano** (la de siempre, por defecto), **Cine**, **Aurora**, **Bosque**,
**Atardecer** y **Negro puro**. Cada muestra enseña sus colores antes de elegirla, y el cambio
se aplica al momento en todas las pantallas, diálogos incluidos.

**Negro puro** deja el fondo totalmente negro, que en una pantalla OLED es lo mismo que
apagado. El tema es de cada aparato: no viaja con la sincronización.

### Tamaño de los pósteres y animaciones

**Tamaño de los pósteres** decide cuántos caben por fila en Películas y Series: en una tele,
3 con **Grandes**, 4 con **Normales** (por defecto) y 5 con **Pequeños**.

**Reducir animaciones** quita el movimiento del fondo de las fichas, la entrada escalonada y el
brillo al enfocar. Pensado para los Fire TV Stick más lentos, donde las animaciones van a
tirones.

## Fuentes

Alta, edición y eliminación de fuentes, y selección de la fuente activa mediante **Usar**. La
eliminación requiere confirmación y borra también el contenido cacheado de esa fuente.

Los campos de cada tipo de fuente se describen en
[Primeros pasos](primeros-pasos.md#alta-de-la-fuente).

La **clave de API de Dispatcharr** es un campo aparte del usuario y la contraseña, y no tiene
nada que ver con la reproducción: sirve para
[ver qué se está viendo en casa](television.md#se-está-viendo-ahora). Sin ella la fuente
funciona igual que siempre.

### Estado de la cuenta

Bajo las fuentes se muestra cuántas conexiones simultáneas tiene la cuenta en uso, con un botón
para volver a preguntárselo al panel.

Importa más de lo que parece: muchas cuentas permiten una sola conexión, y cuando esa plaza
está cogida **todos** los canales fallan de una forma que parece un canal roto. Cuando eso
ocurre, la pantalla de error lo dice con todas las letras en vez de dejar el mensaje genérico.

## Reproducción

### Formato de emisión

`MPEG-TS (.ts)` o `HLS (.m3u8)`. MPEG-TS ofrece mejor compatibilidad con la mayoría de
aparatos; HLS tolera mejor las conexiones lentas.

Se trata de una preferencia: si un canal no responde en el formato indicado, Kanal prueba el
alternativo automáticamente.

### Búfer

| Perfil | Arranque | Búfer mínimo | Búfer máximo |
| --- | --- | --- | --- |
| Bajo | 0,8 s | 1,5 s | 15 s |
| Normal | 1,5 s | 5 s | 30 s |
| Alto | 3 s | 15 s | 60 s |
| Máximo | 5 s | 45 s | 180 s |

El valor de arranque determina cuánta emisión debe acumularse antes de mostrar imagen: los
perfiles altos tardan más en empezar y absorben mejor las variaciones de caudal.

En emisiones en directo, el búfer acumulado depende de lo que el servidor entregue por
delante del punto de emisión. Un proveedor que sirva en tiempo real estricto no permite
acumular los valores máximos, por lo que la diferencia entre perfiles altos resulta menos
perceptible que en contenido bajo demanda.

### Vista previa en la lista de canales

Reproduce el canal enfocado en el panel derecho tras un breve intervalo. Conviene
desactivarla en proveedores con un límite bajo de conexiones simultáneas.

### Aguantar cortes del servidor

Activado por defecto. Ante una interrupción de la emisión:

- reconecta automáticamente hasta seis veces, con espera creciente, indicando
  «Reconectando…» sin abandonar el canal;
- amplía a doce los reintentos por fragmento ante fallos de red, frente a los tres
  habituales.

La reconexión se aplica únicamente a errores de conexión. Los errores de contenedor o de
decodificación indican que los datos llegan dañados desde el origen, y reiniciar la emisión
en cada uno sustituiría un artefacto puntual por una interrupción completa.

### Recordar el último canal

Mantiene la emisión en la vista previa al salir de un canal con ATRÁS. Descrito en
[Televisión en directo](television.md#recordar-el-último-canal).

### User-Agent por defecto

Algunos proveedores sólo responden a agentes concretos. El valor predeterminado corresponde a
VLC. Puede definirse un agente distinto por fuente durante el alta.

### Aspecto de los subtítulos

Tamaño —de pequeños a muy grandes— y estilo: simples, con borde, sobre fondo o amarillos. El
borde y el fondo son lo que los hace legibles sobre una imagen clara; el tamaño por sí solo no.

Se ignora la configuración de subtítulos del sistema a propósito: en un televisor está
enterrada donde nadie la encuentra y la mitad de los aparatos vienen sin ella.

## Guía y contenido

- **Días de guía a descargar** — 1, 2, 3, 5 o 7. Un intervalo mayor prolonga la
  sincronización y aumenta el espacio ocupado.
- **Sincronización automática** — periodicidad con la que se refresca el catálogo al abrir la
  aplicación.
- **Ocultar contenido para adultos** — excluye las categorías marcadas como XXX o +18.

### Ocultar y ordenar

Cada categoría de televisión tiene su interruptor, y el contador dice cuántos canales y
categorías están escondidos. **Volver a mostrar todo** los recupera de una vez.

El orden de la lista de canales se elige aquí: el del proveedor, por número o por nombre.

### Datos de TMDB

Opcional. Con una clave propia de [themoviedb.org](https://www.themoviedb.org/settings/api)
—la «API Key» de la v3 o el «token de lectura» de la v4— las fichas de películas y series
añaden:

- imagen de fondo en alta resolución cuando el panel no la trae, y carátula si falta;
- sinopsis, año, duración, valoración y géneros cuando el panel no los da;
- botón **Tráiler**, que abre el tráiler en la app de YouTube;
- **Reparto** con foto;
- **Más como esto**: recomendaciones de TMDB que **están en tu catálogo** (las que no tienes
  no se enseñan).

Al guardar la clave se comprueba con una consulta de prueba. Sin clave no se consulta nada, y
lo que se busca es sólo el título limpio de la película o serie (sin prefijos como «ES|» ni
etiquetas como «[MULTI-SUB]»). La clave no aparece en el registro.

### PIN parental

Con un PIN puesto, **apagar** el filtro de contenido para adultos lo pide. Sólo en esa
dirección: volver a ponerlo puede hacerlo cualquiera.

Se guarda el resumen criptográfico del código, nunca los dígitos.

## Apagado y ahorro

![Apagado y ahorro](img/ajustes-apagado.png)

### Temporizador de apagado

Permite programar el cierre de la aplicación transcurrido un intervalo, mediante valores
predefinidos entre 15 y 120 minutos o un valor personalizado entre 1 y 720.

Al activarlo se muestra la cuenta atrás. Durante el último minuto aparece un aviso con la
opción **Seguir viendo**, que cancela el temporizador. Al finalizar, la aplicación se cierra.

El temporizador no se conserva entre sesiones.

### Preguntar si sigues ahí

Activado por defecto. Transcurrida una hora sin interacción, la aplicación solicita
confirmación y se cierra si no obtiene respuesta en un minuto. Reduce el consumo de datos y
de energía cuando el aparato queda desatendido.

<img src="img/movil-sigues-ahi.png" width="300" alt="Aviso de inactividad">

Cualquier pulsación del mando se interpreta como respuesta afirmativa.

## Descargas

Ajustes de lo que se guarda en el dispositivo. El detalle de cómo se descarga está en
[Películas y series](peliculas-y-series.md#descargas).

### Sólo por Wi-Fi

Activado de fábrica. Con datos móviles las descargas no fallan: quedan **esperando**, y
arrancan solas en cuanto vuelve la Wi-Fi.

### Borrar al terminar de ver

Desactivado de fábrica. Cuando una película o un episodio se ve hasta el final, el fichero se
borra solo. Pensado para llevar cosas en un viaje sin acabar con el móvil lleno.

### Espacio para descargas

Un techo para el conjunto: **sin límite** (por defecto), 2, 5, 10, 20 o 50 GB. Al alcanzarlo
no se aceptan descargas nuevas y se avisa en la ficha. Con independencia de esto, si el
dispositivo se está quedando sin sitio tampoco se empieza.

## Perfiles

Cada perfil tiene sus propios **favoritos** y su propio **Seguir viendo**; las fuentes, los
ajustes y las descargas son comunes. El perfil **Principal** existe siempre y es el que había
antes de los perfiles, así que no se pierde nada al actualizar.

- **Nuevo perfil**: nombre y, si se quiere, **Perfil infantil**.
- Cada perfil se puede renombrar, usar o borrar (el principal no se borra).
- **Preguntar al abrir**: con más de un perfil, Kanal arranca en «¿Quién está viendo?». Desde
  cualquier pantalla se cambia con **Perfil**, al final de la barra lateral.

Un **perfil infantil** activa siempre el filtro de contenido para adultos y quita **Ajustes**
de la barra. Para pasar de él a otro perfil se pide el [PIN parental](#pin-parental); sin PIN
puesto se puede salir libremente, y Kanal lo recuerda al crear el perfil.

La sincronización con Cabazo sólo lleva los favoritos y el historial del perfil principal.

## Aplicación

- **En la pantalla de inicio de la tele** — en Android TV y Google TV (Android 8 o superior)
  publica una fila **Seguir viendo** con lo que está a medias y un canal **Kanal · Favoritos**
  con tus películas y series favoritas; elegir una abre la ficha o continúa la reproducción.
  No aparece en Fire TV, que no tiene esas filas.
- **Buscar actualizaciones automáticamente** — consulta las releases del repositorio al
  abrir la aplicación, con un intervalo mínimo de seis horas.
- **Registro detallado de red** — añade una entrada por cada petición HTTP. Recomendable sólo
  durante la investigación de un fallo.
- **Versión instalada**, con acceso a **Buscar actualizaciones**, **Descargar e instalar** y
  **Ver registro**.

### Qué tarda una sincronización

Los catálogos que no han cambiado no se vuelven a escribir. La descarga es inevitable —el panel
no ofrece forma de preguntar si algo cambió— pero vaciar y reinsertar decenas de miles de filas
sí, y es la parte que más pesa en una actualización sin novedades.

El registro anota el tiempo total y qué catálogos se saltaron.

### Borrar historial

Vacía la lista de reproducciones pendientes y el contenido visto recientemente. No afecta a
los favoritos.

### Vaciar caché de contenido

Elimina el catálogo y la guía descargados. Requiere sincronizar de nuevo. Resulta útil tras
una sincronización interrumpida.
