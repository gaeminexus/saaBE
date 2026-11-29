# API + DISEÑO — Bandeja electrónica: pantalla de carga de TXT y consulta de cargas

**Equipo:** `omen-saa-2` · **Creado:** 2026-09-16 · **Estado:** congelado, despachado
**Espejo:** `saaFE/docs/cxp/API-CARGAS-TXT-BANDEJA-ELECTRONICA.md`

> *«Debe existir una pantalla de carga de txt y otra de consulta de cargas, ya que actualmente tenemos más de 300
> cargas de txt y es extremadamente complicado consultar cargas anteriores. Deberían existir filtros por fecha de
> carga o período contable. Sería ideal contar con una pantalla muy amigable de carga, que no solo permita escoger
> el archivo sino arrastrarlo, y otra de consulta completa.»* — usuario, 2026-09-16

Sin DDL: la tabla ya guarda todo lo que hace falta.

---

## 1. Lo que hay hoy (medido)

- **`PGS.CRTX`** (`CargaArchivoTxt`) ya tiene: empresa (`CRTXPJRQ`), usuario (`CRTXUSAR`), **fecha de carga**
  (`CRTXFCGA`), nombre del archivo (`CRTXNARV`), totales (`CRTXTTLR` leídos, `CRTXRGNV` nuevos, `CRTXRGDP`
  duplicados, `CRTXRGND` novedades), estado (`CRTXESTD`), observación y **período contable** (`PRDOCDGO`).
- **REST `crtx`**: `getAll`, `getId`, `getByEmpresa/{idEmpresa}`, `selectByCriteria`, `DELETE`. **`getByEmpresa`
  devuelve las 300 y pico sin filtro ni tope** — es lo que hace impracticable la consulta.
- **La carga del TXT vive dentro de la bandeja electrónica** (`bandeja-electronica.component.ts:134`), mezclada con
  el trabajo diario sobre los documentos de una carga.
- El resumen de una carga ya existe: `GET /carga-documentos/resumen/{idCargaTxt}`.

## 2. Endpoint NUEVO — buscar cargas

```
GET /SaaBE/rest/crtx/buscar?idEmpresa=1236&desde=2026-08-01&hasta=2026-08-31
                           &idPeriodo=57&nombreArchivo=RECI&estado=1&limite=100
```

| Param | Regla |
|---|---|
| `idEmpresa` | **obligatorio** → sin él, `400 {"mensaje": …}` |
| `desde` / `hasta` | `yyyy-MM-dd`, sobre `CRTXFCGA`, inclusive los dos |
| `idPeriodo` | `PRDOCDGO` exacto |
| `nombreArchivo` | contiene, sin distinguir mayúsculas |
| `estado` | exacto |
| `limite` | por defecto **100**, máximo 500 |

**200** — más recientes primero:

```json
[{ "idCarga": 312, "fechaCarga": "2026-08-14", "nombreArchivo": "RECIBIDOS_08.txt",
   "totalLeidos": 68, "nuevos": 60, "duplicados": 6, "novedades": 2,
   "estado": 1, "estadoTexto": "…", "usuario": "MMOREJON",
   "periodo": { "idPeriodo": 57, "nombre": "AGOSTO 2026" },
   "registrados": 58, "pendientes": 8, "noAceptados": 2 }]
```

- `registrados` / `pendientes`: documentos de esa carga ya registrados en BD (estado 3) y los que no. **Si contarlos
  encarece la consulta, se devuelven en `null`** y la pantalla no los muestra: **medirlo antes, no suponerlo**.
- **`noAceptados`** (lote #21): documentos de esa carga marcados «No aceptada» (estado 8). Salen aparte y **no cuentan como
  pendientes**: `pendientes = total − registrados − noAceptados`.
- Sin resultados → `200 []`, nunca un error.
- `fechaCarga` como texto `yyyy-MM-dd` (trampa de Jackson, CLAUDE.md §Serialización).

Nada más cambia en el backend: la carga sigue siendo `POST /carga-documentos/cargarTxt` y el detalle
`GET /carga-documentos/resumen/{idCargaTxt}`.

## 3. Pantallas

### 3.1 `menucuentaxpagar/procesos/carga-txt` — **Carga de TXT**
- Zona grande de **arrastrar y soltar**, y también botón para elegir el archivo. Al soltar: nombre, tamaño y
  botón Cargar. Sólo `.txt`; otra extensión → mensaje, sin llamar al backend.
- Al terminar, tarjeta con el resultado real que ya devuelve `cargarTxt` (leídos, nuevos, duplicados, novedades) y
  dos botones: **«Ir a la bandeja de esta carga»** y **«Cargar otro archivo»**.
- **La carga sale de la bandeja electrónica**: esa pantalla queda para trabajar los documentos.

### 3.2 `menucuentaxpagar/procesos/consulta-cargas` — **Consulta de cargas**
- Filtros: **fecha de carga desde/hasta**, **período contable** (combo), nombre del archivo y estado. Por defecto,
  el mes en curso.
- Tabla paginada: fecha, archivo, período, usuario, leídos, nuevos, duplicados, novedades, estado y acciones.
- Acciones por fila: **Ver documentos** (abre la bandeja en esa carga) y **Exportar CSV** del listado filtrado.
- Ordenar por fecha de carga, descendente por defecto.
- ⚠️ Si la tabla lleva paginador o `matSort`, el enganche va con el método **idempotente** del §9 del
  `REGISTRO-RESERVAS-EQUIPOS.md`: un `@ViewChild` dentro de un `@if` se resuelve `undefined` y la tabla queda
  mostrando la primera página de 300 cargas sin decirlo.

### 3.3 Menú
En «Cuentas por pagar → Procesos»: **Carga de TXT**, **Consulta de cargas**, **Bandeja electrónica**, en ese orden.
Permisos: los que ya gobiernan la bandeja; **no se inventa un permiso nuevo** (darlo de alta es del usuario).

## 3b. «No aceptada» (lote #21)

El TXT del SRI trae las facturas emitidas al fondo, pero el fondo puede decidir no hacerse cargo de alguna (p. ej. servicio no
recibido). Antes quedaba pendiente para siempre. Estado nuevo **`NO_ACEPTADO` = 8** en `EstadoDocumentoCxp` (rubro 175, PDTR 1401).
**No se pre-clasifican productos antes del registro**; la pantalla de clasificación por lote queda como está.

| Acción | Endpoint | Body | Respuesta |
|---|---|---|---|
| Marcar | `POST /SaaBE/rest/dcxp/noAceptar` | `{ "ids": [101, 102], "motivo": "servicio no recibido", "usuario": "NOMBRE" }` (o `"idUsuario": 7`; con los dos manda `usuario`, validado como en los demás servicios) | `200 {exito, marcados:[ids], omitidos:[{idDocumentoCxp, motivo}], mensaje}` |
| Revertir | `POST /SaaBE/rest/dcxp/revertirNoAceptado/{id}` | `{ "usuario": "NOMBRE" }` (o `{ "idUsuario": 7 }`) | `200 {exito, idDocumentoCxp, estadoDocumento, mensaje}` |

- **Motivo obligatorio** (hasta 500 caracteres). `400` sin usuario válido; `409` con `{ "error": "…" }` si falta el motivo o los ids, o
  si al revertir el documento no está en estado 8. Un documento que no se puede marcar **no hace fallar el lote**: vuelve en `omitidos`.
- **Desde qué estados se marca:** 1 LEIDO, 2 XML_CARGADO, 4 ERROR, 5 NOVEDAD y 6 REVERTIDO (todos sin registro vigente en las tablas
  destino). **Nunca** desde 3 REGISTRADO_BD (hay registros y asiento: se anula o se revierte) ni 7 ANULADO (terminal). Sin asiento ni registro.
- **Reversible:** al marcar se guardan el estado anterior (`estadoAnteriorNoAceptado`), el motivo, el usuario y la fecha; al revertir el
  documento vuelve a ese estado y se guardan quién y cuándo revirtió (`usuarioReversionNoAceptado`, `fechaReversionNoAceptado`). Los campos
  viajan en el `DocumentoCxp` (`GET /dcxp/getId/{id}`).
- **Ningún camino de registro lo acepta:** cargar XML, `procesarXml`/registrar, crear productos y registrar, marcar reembolso y la descarga
  del XML del SRI rechazan un documento no aceptado (`409 NO_ACEPTADO: … Revierta la marca antes de procesarlo`). Una nueva carga del TXT
  **no lo toca** (cuenta como duplicado, sin novedad) y el detector de «desaparecidos» lo salta.
- **Semáforo** (`/prdo/controlCierre`, grupo CXP): control informativo **`FACTURAS_TXT_NO_REGISTRADAS`**: facturas del TXT del período del
  corte que no están registradas (3), anuladas (7) ni no aceptadas (8), con cantidad, total y las primeras 10 (comprobante y RUC del
  emisor). **Siempre ADVERTENCIA** (OK si no hay), nunca ERROR, nunca en el candado.
- Límite conocido: el `PUT`/`POST /dcxp` genérico (guardar un `DocumentoCxp` completo) no valida estados; la marca se hace por las acciones de arriba.

## 4. Despliegue

WAR → FE. **DDL antes del WAR:** `cxp/sql/omen1-04-no-aceptada-documento-cxp.sql` (seis columnas en `PGS.DCXP` y el detalle 8 del rubro 175). El resto: sin SQL. El FE nuevo contra un WAR viejo: la consulta de cargas responde 404 y la pantalla muestra el
error; la carga del TXT sigue funcionando porque usa el endpoint de siempre.
