# Películas y series

## Catálogos

![Películas](img/peliculas.png)

Las categorías del proveedor ocupan la columna izquierda y las carátulas la rejilla derecha.
El botón superior alterna el criterio de ordenación: orden del proveedor, nombre, añadido
recientemente o valoración.

Las series disponen de una sección equivalente.

Al volver de una ficha, el catálogo conserva el punto por el que iba y deja el foco sobre la
película o la serie que se abrió.

## Fichas

La ficha de una película muestra carátula, sinopsis, año, duración, valoración, géneros,
dirección y reparto sobre la imagen de fondo de la película, que se mueve despacio. Si el panel
no tiene fondo, se usa la carátula difuminada. Al abrirla, el foco está en **Reproducir** (o
**Continuar**); debajo están **Añadir a favoritos**, **Enviar a…**, **Descargar** y **Volver**,
que pasan a la línea siguiente si no caben, así que con el mando siempre se llega a todos.

En las series, la información y los botones quedan a la izquierda y los episodios a la
derecha, con el selector de temporada encima. El foco empieza en el primer episodio, y la
flecha izquierda lleva directamente a **Añadir a favoritos**. Al volver de un episodio, el foco
vuelve a él. Los títulos de episodio que repiten el nombre de la serie se muestran sin él, y los
episodios sin imagen usan la de la serie.

En un móvil todo va en una sola columna: la imagen arriba y debajo la ficha y los episodios.

Con una [clave de TMDB](ajustes.md#datos-de-tmdb) las fichas suman **Tráiler**, el **Reparto**
con foto y **Más como esto** (recomendaciones que están en tu catálogo, que se abren con OK), y
rellenan el fondo, la sinopsis y los demás datos que el panel no trae.

Los metadatos proceden del panel. Su disponibilidad varía según el proveedor: los campos
ausentes no se muestran. Kanal admite las variaciones habituales de formato, como valores
numéricos enviados como texto o colecciones vacías representadas mediante `{}`.

## Reanudación

Kanal registra la posición de cada película y episodio. Al abrirlos de nuevo, el botón
principal ofrece continuar desde ese punto, con la alternativa de empezar desde el principio.

La posición se guarda al pausar, al salir de la reproducción y cada quince segundos mientras se
reproduce, de modo que no se pierde si la aplicación se cierra de forma inesperada. El
contenido reproducido más allá del 95 % se considera terminado y deja de ofrecerse para
continuar.

El contenido pendiente aparece en la portada, bajo **Continuar viendo**, con indicación del
progreso. Los títulos completados dejan de mostrarse.

El historial se almacena en el aparato y puede borrarse desde
[Ajustes](ajustes.md#borrar-historial).

## Descargas

En la ficha de una película está **Descargar**, y en la de una serie **Descargar la
temporada** más una flecha en cada episodio para bajarlos de uno en uno. El botón va contando
lo que lleva —`Descargando 34 %`— y acaba en **Descargada**.

Los ficheros se guardan en **`Descargas/Kanal`**, con el nombre del contenido, así que se ven
desde cualquier explorador de ficheros y se pueden copiar o abrir con otro reproductor. En
Android 6 a 9 sin permiso de almacenamiento (los Fire TV Stick, por ejemplo) van a la carpeta
propia de Kanal, `Android/data/com.mateof.kanal/files/Download/Kanal`.

### Grabar un canal

En el menú del reproductor de un canal en directo está **Grabar**: hasta que acabe el programa
en emisión (si hay guía) o 30, 60, 90, 120 o 180 minutos. La grabación aparece en Descargas
mientras se hace, con lo que ocupa y el tiempo que queda, y se reproduce desde ahí como
cualquier descarga. **Parar la grabación**, en el mismo menú o en Descargas, la cierra y
conserva lo grabado. Si la emisión se corta, se reconecta sola y sigue en el mismo fichero.

Una grabación ocupa **otra conexión de la cuenta** mientras dura, además de la que usa el
reproductor. Los canales que el panel sólo da en HLS no se pueden grabar y lo dice.

El apartado **Descargas** del menú reúne lo que está en marcha y lo que ya está en el
dispositivo, con el espacio que ocupa. Al pulsar sobre algo descargado, se reproduce; una
pulsación larga abre el menú con **Borrar del dispositivo**, **Borrar la serie entera**,
**Detener** y **Reintentar**.

Una vez descargado, **al darle a reproducir se usa la copia local**, incluso sin conexión. Si
el fichero desapareció —lo borraste desde el explorador, por ejemplo— la reproducción cae
sola en el servidor, sin dar error.

Lo que **no** se puede descargar: los canales en directo, que no tienen final, y las listas
que sirven el contenido en HLS (`.m3u8`), que no es un fichero sino una sucesión de trozos.

Y un detalle que conviene saber: **cada descarga ocupa una conexión de tu cuenta** mientras
dura, igual que si estuvieras viendo algo. Con un límite de conexiones bajo, descargar y ver
la tele a la vez puede no caber.

## Enviar a otro aparato

Las películas ofrecen **Enviar a…** en su ficha, y los episodios responden a una pulsación
larga en la lista. En ambos casos el contenido se envía sin abrirse aquí. Ver
[Televisión en directo](television.md#enviar-a-otro-aparato) para los detalles.

## Favoritos

Canales, películas y series admiten marcado como favoritos, y todos ellos se agrupan en la
sección **Favoritos**. En la lista de canales, además, **Favoritos** figura como una categoría
más de la franja superior.

## Búsqueda

La búsqueda abarca canales, películas y series de la fuente activa a partir de dos
caracteres, sin distinguir mayúsculas ni acentos.

Si el aparato tiene reconocimiento de voz (Android TV y Google TV, y la mayoría de móviles),
junto al campo aparece **Hablar**: se dice el título y se busca. La tecla de búsqueda del mando,
si la tiene, abre la búsqueda y empieza a escuchar, y la búsqueda global del sistema también
entra aquí.

En la ordenación alfabética de canales se ignora la numeración inicial, de modo que entradas
como `101. La 1` o `|ES| La 1` se ordenan por el nombre del canal.
