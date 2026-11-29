# L-5 — Una sola fuente de datos personales para la G41 y la G45, y la misma regla de género

**Equipo 2 (`omen-saa-2`), 2026-11-28.** Pedido del líder: versión de producción del lunes 30-nov
(`AUDITORIA-CONTROLES-VERSION-PRODUCCION.md` §3.1 L-5, filas J06, J08 y J09). Base: `origin/ear/siguiente`
`f1d4069c`. Rama BE `omen2-l5-fuente-unica-g41-g45`. Sin frontend. Lo integra `omen-saa-1-arb`.

## 1. El problema, medido en el código
- **G41** (`GeneracionG41ServiceImpl.guardar`, ~l.160-183): toma el género, el estado civil y la fecha de
  nacimiento **solo** de `CRD.EXTR` por cédula (`exterService.selectByCedula(id).get(0)`). La fecha de ingreso
  sale de `PRTC.PRTCFCIF`, y si falta queda nula.
- **G45** (`GeneracionG45ServiceImpl`, ~l.186-215): también lee **solo** de EXTR, pero traduce el género con
  la **primera letra**: `H` → M, `M` → F, y cualquier otra letra pasa tal cual. Un `M` o un `MASCULINO`
  guardado en EXTR sale **F**. La G41 usa `codigoGenero` (`:206`), que entiende `H`/`M`/`MASC` → M y
  `MUJ`/`F`/`FEM` → F.
- La ficha que edita el usuario (ENTD: `sexo`, `estadoCivil`, `fechaNacimiento`) **no la lee ningún
  generador**. Corregir la ficha no corrige las G.

## 2. La decisión: la ficha manda, EXTR solo completa lo que la ficha no tiene

Pasar a leer **solo** la ficha haría perder datos: la ficha de los migrados puede estar vacía donde EXTR está
completo, y la regresión exige que las G de julio salgan iguales a la 867 «salvo los casos corregidos».

Por eso, **campo por campo**:
1. Si la ficha (ENTD) tiene el dato, va el de la ficha.
2. Si no, va el de EXTR, como hoy.
3. Si ninguno lo tiene, va nulo, como hoy, y lo marca la validación (C39) o el paso de faltantes (L-6).

Con eso, corregir la ficha corrige las G (la prueba J-3 de la auditoría), y lo que solo existía en EXTR no se
pierde. Es una sola **regla** de origen para las dos G, en un solo lugar.

### Helper único: `com.saa.ejb.rpr.serviceImpl.DatosPersonalesG`
Clase de reglas puras (`static`), que reciben los valores ya leídos y no consultan la base:

| Método | Regla |
|---|---|
| `codigoGenero(String)` | **se mueve aquí** desde `GeneracionG41ServiceImpl.codigoGenero` con la misma lógica, y la G41 la llama desde aquí. Además acepta `M`/`F` de una letra, que es como guarda la ficha (`ENTDSEXO`, CHECK M/F) |
| `genero(String sexoFicha, String generoExtr)` | `codigoGenero(sexoFicha)` si no es nulo; si no, `codigoGenero(generoExtr)` |
| `estadoCivil(String nombreEstadoCivilFicha, String estadoCivilExtr)` | `GeneracionG41ServiceImpl.codigoEstadoCivil(nombreFicha)` si no es nulo; si no, sobre el de EXTR. La ficha guarda la FK `ESCVCDGO`: se pasa el **nombre** del catálogo (`entidad.getEstadoCivil().getNombre()` o el campo equivalente de `EstadoCivil`) |
| `fechaNacimiento(String fechaFicha, LocalDateTime fechaExtr)` | la fecha de la ficha **parseada** si es válida (≥ 1901 y no futura); si no, la de EXTR |
| `fechaIngreso(LocalDateTime prtcfcif, LocalDate primerAporte)` | **D-152:** `PRTCFCIF` si no es nulo; si no, la fecha del primer aporte; si no, nulo |

- **El parser de la fecha de la ficha:** el mismo criterio que el L-4 (`ContratoAdhesionParametros.fechaNacimiento`,
  `ejb/crd/util`, ~l.110). Si el L-4 sacó un método compartido, **no se lo importa desde esta rama**, porque son
  ramas aparte: se copia la lógica en un método privado de `DatosPersonalesG` y se deja anotado que es la misma.
- **G41 y G45** cambian su bloque de EXTR para usar el helper. La G45 deja de traducir por la primera letra.
- **La entidad:** la G41 la tiene en `g42.getEntidad()`, y la G45 en la variable `entidad` (ver `:213`). Si no
  hay entidad, se usa solo EXTR, como hoy.
- **Provincia, cantón, parroquia y patrimonio** de la G45 siguen como están: no son parte del L-5.

### Primer aporte (D-152)
Una consulta nueva en el DAO de aportes (`AporteDaoService`, con JavaDoc, como pide CLAUDE.md):
`LocalDate selectFechaPrimerAporte(Long codigoEntidad)` = la fecha **mínima** de los aportes de la entidad, con
**el mismo criterio de vigencia y la misma columna de fecha que usan las consultas de saldo de la G42**
(`AporteDaoServiceImpl` ~l.809, 828 y 852, según la auditoría). Hay que copiar ese filtro, sin inventar otro. Si
no hay aportes, devuelve `null`. Al ir dentro de la generación de G, cualquier error de base se absorbe y
devuelve `null`, con el patrón de `docs/general/CORRECCION_MANEJO_EXCEPCIONES_DAO.md`.

## 3. Medición antes de desplegar: `crd/sql/e2-114`
`docs/logica-negocio/crd/sql/e2-114-medir-ficha-vs-extr.md` (solo lectura, **sin cédulas**):
- los valores distintos de `EXTRGNRO` con su conteo (lo pide la auditoría §5.4);
- cuántos partícipes tienen la ficha **distinta** de EXTR en género, estado civil y fecha de nacimiento: son los
  que van a cambiar en las G con este pedido;
- cuántos no tienen `PRTCFCIF` y sí tienen aportes: son los que va a llenar el D-152.

## 4. Pruebas
- **Sin framework:** un `main` en `tools/pruebas/` sobre `DatosPersonalesG`. Casos:
  - `codigoGenero` de `H`, `HOMBRE`, `M`, `MASCULINO`, `F`, `FEMENINO`, `MUJER` y vacío;
  - `genero("F", "HOMBRE")` da F, porque manda la ficha;
  - `genero(null, "MASCULINO")` da M, que es el caso que hoy la G45 invierte;
  - `fechaIngreso(null, 2020-03-15)` da 2020-03-15;
  - fecha de la ficha `1800-01-01` con EXTR válida da la de EXTR.
- **Del líder (§4 J-3, J-4):** regenerar la G41 y la G45 de julio en su copia. Salen iguales a la 867 salvo los
  casos que cuenta el `e2-114`. Un partícipe de prueba con la ficha cambiada sale con el dato nuevo en las dos
  G, y el mismo género en ambas. Uno sin `PRTCFCIF` y con aportes sale con la fecha del primer aporte.
- `mvn -o -q compile`.
