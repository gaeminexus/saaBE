# e2-120 — Nodo de permiso «APROBAR NOVEDAD» (RRHH #20, ítem 23 c)

**Equipo 2, 2026-11-29.** Diseño: `rhh/RRHH-20-MOTOR-NOMINA-9-17-18-23.md` §23 (c). Precedente: `C25-FE-01`.
- Agrega **un** nodo al árbol de permisos de SAA (`SCP.PJRQ`, `PGSPCDGO = 11`):
  `1572 APROBAR NOVEDAD`, nivel 5, padre `1534` (SAA > RECURSOS HUMANOS > PROCESOS > NOVEDADES DEL PERIODO).
- En el FE es `Permisos.RRH_APROBAR_NOVEDAD`. En el BE es la propiedad `saa.rhh.permisoAprobarNovedad`, que vale 1572 por
  defecto.
- **Cuándo correrlo:** antes de encender `saa.rhh.aprobacionNovedadSeparada`, o antes de subir el FE si el interruptor
  de permisos (rubro 7, detalle 1) está en 1. Con el interruptor en 1 y el nodo ausente, el SP niega: nadie podría
  aprobar.
- `SCP.PJRQ` guarda también empresas y usuarios, así que el código tiene que estar libre en **toda** la tabla.
- Los `.sql` son puros, sin `SET`, `DEFINE` ni `WHENEVER`. **No se ha ejecutado en ninguna base.**
- **Asignar el permiso a los usuarios** que aprueban se hace después, en la pantalla de seguridades, como con
  cualquier otro nodo. Este script no da permiso a nadie.
- **A qué perfil.** La recomendación es asignarlo solo al perfil de quien autoriza la nómina, el responsable de RRHH o
  la gerencia, y **no** al perfil del operador que captura las novedades. Separar captura y aprobación es justamente el
  punto del ítem 23. Quién ocupa ese perfil en ASOPREP lo decide el usuario. Mientras el interruptor de permisos esté
  en 0, la asignación no tiene efecto.

## Bloque 0 — Controles ANTES

```sql
SELECT 'BLOQUE 0.1 - 1572 libre' AS bloque, PJRQCDGO, PGSPCDGO, PJRQNMBR
  FROM SCP.PJRQ
 WHERE PJRQCDGO = 1572;
```
Esperado: **0 filas**. Si da una fila, **no se corre**: avisar al árbitro del equipo 2, que mueve el código y lo
cambia en el FE y en la propiedad.

```sql
SELECT 'BLOQUE 0.2 - padre' AS bloque, PJRQCDGO, PGSPCDGO, PJRQNMBR, PJRQNVLL, PJRQCDPD
  FROM SCP.PJRQ
 WHERE PJRQCDGO = 1534 AND PGSPCDGO = 11;
```
Esperado: **1 fila**, `NOVEDADES DEL PERIODO`, nivel 4. ⚠ El 2026-11-10 se vio que en la copia de producción del
9-nov **el `lap1-15` no estaba aplicado**: allí la numeración del árbol es otra. Si da 0 filas, o el nombre no es
NOVEDADES DEL PERIODO, **no se corre**. Hay que localizar el nodo de novedades de RRHH en ese árbol (bloque 0.4) y
decidir con el árbitro de qué padre se cuelga y con qué código.

```sql
SELECT 'BLOQUE 0.3 - secuencia' AS bloque, SEQUENCE_OWNER, SEQUENCE_NAME, LAST_NUMBER
  FROM ALL_SEQUENCES
 WHERE SEQUENCE_OWNER = 'SCP' AND SEQUENCE_NAME = 'SQ_PJRQCDGO';
```
Esperado: 0 filas, o `LAST_NUMBER > 1572`. Si da 1572 o menos, **no se corre**: la secuencia entregaría ese código a
un usuario o empresa nuevo.

```sql
SELECT 'BLOQUE 0.4 - novedades RRHH en el arbol' AS bloque, PJRQCDGO, PJRQNMBR, PJRQNVLL, PJRQCDPD
  FROM SCP.PJRQ
 WHERE PGSPCDGO = 11 AND UPPER(PJRQNMBR) LIKE '%NOVEDAD%'
 ORDER BY PJRQCDGO;
```
Informativo, para el caso de que el bloque 0.2 falle.

## Bloque 1 — Inserción (solo si 0.1 = 0 filas, 0.2 = 1 fila y 0.3 sin conflicto)

```sql
INSERT INTO SCP.PJRQ (PJRQCDGO, PGSPCDGO, PJRQNMBR, PJRQNVLL, PJRQCDPD, PJRQINGR)
VALUES (1572, 11, 'APROBAR NOVEDAD', 5, 1534, 1);
```

## Bloque 2 — Control DESPUÉS (decisivo)

```sql
SELECT 'BLOQUE 2 - nodo' AS bloque, PJRQCDGO, PGSPCDGO, PJRQNMBR, PJRQNVLL, PJRQCDPD
  FROM SCP.PJRQ
 WHERE PJRQCDGO = 1572;
```
Esperado: 1 fila, árbol 11, nivel 5 y padre 1534. Después se hace `COMMIT;`, a mano.

**Secuencia.** La PK es explícita. Si el bloque 0.3 mostró una secuencia con `LAST_NUMBER > 1572`, no hay nada que
sincronizar. Si no existe la secuencia, tampoco.

## Reverso (comentado)

```sql
-- DELETE FROM SCP.PJRQ WHERE PJRQCDGO = 1572 AND PGSPCDGO = 11;
```
⚠ Si ya se asignó el permiso a usuarios, la asignación también hay que quitarla. Revisar las tablas de asignación del
módulo de seguridades antes de borrar el nodo.
