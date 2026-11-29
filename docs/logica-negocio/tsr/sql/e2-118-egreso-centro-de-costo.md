# e2-118 — Centro de costo en el egreso de tesorería (`TSR.EGRS.CNCSCDGO`) · N-8 (b2)

**Equipo 2, 2026-11-28.** Diseño: `sri/N8-SUSTENTO-Y-CENTRO-DE-COSTO.md`, bloque (b2).

**Para qué sirve.** El egreso no arma su asiento al registrarse: lo arma al pagarse
(`PagoProgramadoServiceImpl.contabilizarPagoEgreso`). El centro elegido en pantalla tiene que guardarse en el egreso
para que llegue al asiento. La FK usa el nombre de la PK referenciada, `CNCSCDGO`, la misma convención que
`CNT.DTAS.CNCSCDGO`.

⛔ **Este DDL se corre ANTES de desplegar el WAR que trae N-8.** La entidad `Egreso` mapea la columna, y sin ella
toda lectura de egresos falla con ORA-00904 (regla 9 del árbitro). Es DDL, así que confirma solo. Los `.sql` van puros.

## Bloque 0 — Control ANTES: la columna no existe y la tabla está donde se espera

```sql
SELECT 'BLOQUE 0 - columna' AS bloque, COUNT(*) AS ya_existe
  FROM all_tab_columns
 WHERE owner = 'TSR' AND table_name = 'EGRS' AND column_name = 'CNCSCDGO';
```
Esperado: `0`. Si da 1, **no** se corre el bloque 1: avisar al árbitro del equipo 2.

```sql
SELECT 'BLOQUE 0 - tablas' AS bloque, owner, table_name
  FROM all_tables
 WHERE (owner = 'TSR' AND table_name = 'EGRS') OR (owner = 'CNT' AND table_name = 'CNCS');
```
Esperado: dos filas.

## Bloque 1 — DDL

```sql
ALTER TABLE TSR.EGRS ADD (CNCSCDGO NUMBER);
```

```sql
ALTER TABLE TSR.EGRS ADD CONSTRAINT FK_EGRS_CNCS FOREIGN KEY (CNCSCDGO) REFERENCES CNT.CNCS (CNCSCDGO);
```
> Si el segundo falla con ORA-01031 o ORA-00942, el usuario de TSR no tiene `REFERENCES` sobre `CNT.CNCS`. La columna
> ya quedó creada y la aplicación funciona sin la FK. Para agregarla, corre antes, como `CNT` o como DBA:
> `GRANT REFERENCES ON CNT.CNCS TO TSR;` y después repite el `ALTER`.

## Bloque 2 — Control DESPUÉS

```sql
SELECT 'BLOQUE 2 - columna' AS bloque, column_name, data_type, nullable
  FROM all_tab_columns
 WHERE owner = 'TSR' AND table_name = 'EGRS' AND column_name = 'CNCSCDGO';
```
Esperado: una fila, `NUMBER`, `Y`.

```sql
SELECT 'BLOQUE 2 - fk' AS bloque, constraint_name, status
  FROM all_constraints
 WHERE owner = 'TSR' AND table_name = 'EGRS' AND constraint_name = 'FK_EGRS_CNCS';
```
Esperado: una fila, `ENABLED`. Si no aparece, revisa la nota del bloque 1.

## Reverso (comentado)

```sql
-- ALTER TABLE TSR.EGRS DROP CONSTRAINT FK_EGRS_CNCS;
-- ALTER TABLE TSR.EGRS DROP COLUMN CNCSCDGO;
```
⚠ El reverso solo sirve con un WAR que no mapee la columna.
