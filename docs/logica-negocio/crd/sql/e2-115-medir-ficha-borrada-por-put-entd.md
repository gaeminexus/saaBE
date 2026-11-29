# e2-115 — Qué borró de la ficha el PUT /entd de `entidad-edit` y `participe-info`

**Equipo 2, 2026-11-28.** Solo lectura. `.sql` puros: sin `WHENEVER`, `SET`, `DEFINE`, `PROMPT` ni `COLUMN`.
**Sin cédulas ni nombres**: solo conteos. Cada `SELECT` empieza con una columna `bloque` para que el resultado se
identifique solo al pegarlo.

## El defecto que se mide
Hasta L-4 FE (saaFE `85c3878c`), `entidad-edit` y `participe-info` armaban el `PUT /entd` solo con los campos de
su formulario. El backend hace `merge` desnudo (registro de reservas §8.2) y graba en NULL todo lo que no viaja:

| Pantalla | Campos que se borraban en cada guardado |
|---|---|
| `entidad-edit` | estado civil (`ESCVCDGO`) y rol petro comercial (`ENTDRLPC`) |
| `participe-info` | estado civil, rol petro comercial, sexo (`ENTDSEXO`) y cargas familiares (`ENTDNMCF`) |

## Qué se puede saber y qué no
- **Estado civil y sexo:** EXTR guarda los dos (`EXTRESCV` y `EXTRGNRO`). Una ficha con el campo vacío y EXTR lleno
  es **recuperable**, aunque no hay forma de probar que el vacío lo causó este defecto y no la migración. El bloque 3
  separa las fichas que tienen una modificación registrada.
- **Rol petro comercial y cargas familiares:** **no hay copia en ningún lado.** Solo se cuenta cuántos están vacíos y,
  de esos, cuántos tienen modificación registrada (`ENTDUSMD`/`ENTDFCMD` no nulos): es la **pista** de que pasaron por
  una de las dos pantallas. No es una prueba: `ENTDFCMD` es texto y también lo sellan otros procesos.
- Se cuentan solo las **personas naturales con ficha de partícipe** (con fila en `CRD.PRTC`). Se excluye el RUC de
  persona jurídica (13 dígitos con tercer dígito 6 o 9), que no tiene esos datos.

## Bloque 1 — Universo

```sql
SELECT 'BLOQUE 1 - universo' AS bloque,
       COUNT(*)                                                         AS participes_persona_natural,
       SUM(CASE WHEN e.ENTDUSMD IS NOT NULL OR e.ENTDFCMD IS NOT NULL THEN 1 ELSE 0 END) AS con_modificacion_registrada
  FROM CRD.ENTD e
 WHERE EXISTS (SELECT 1 FROM CRD.PRTC p WHERE p.ENTDCDGO = e.ENTDCDGO)
   AND NOT (LENGTH(TRIM(e.ENTDNMID)) = 13 AND SUBSTR(TRIM(e.ENTDNMID), 3, 1) IN ('6', '9'));
```

## Bloque 2 — Campos vacíos en la ficha, con y sin modificación registrada

```sql
SELECT 'BLOQUE 2 - vacios' AS bloque,
       SUM(CASE WHEN e.ESCVCDGO IS NULL THEN 1 ELSE 0 END)                                AS estado_civil_vacio,
       SUM(CASE WHEN e.ESCVCDGO IS NULL AND (e.ENTDUSMD IS NOT NULL OR e.ENTDFCMD IS NOT NULL) THEN 1 ELSE 0 END) AS estado_civil_vacio_modificada,
       SUM(CASE WHEN e.ENTDSEXO IS NULL THEN 1 ELSE 0 END)                                AS sexo_vacio,
       SUM(CASE WHEN e.ENTDSEXO IS NULL AND (e.ENTDUSMD IS NOT NULL OR e.ENTDFCMD IS NOT NULL) THEN 1 ELSE 0 END) AS sexo_vacio_modificada,
       SUM(CASE WHEN e.ENTDRLPC IS NULL THEN 1 ELSE 0 END)                                AS rol_petro_vacio,
       SUM(CASE WHEN e.ENTDRLPC IS NULL AND (e.ENTDUSMD IS NOT NULL OR e.ENTDFCMD IS NOT NULL) THEN 1 ELSE 0 END) AS rol_petro_vacio_modificada,
       SUM(CASE WHEN e.ENTDNMCF IS NULL THEN 1 ELSE 0 END)                                AS cargas_vacio,
       SUM(CASE WHEN e.ENTDNMCF IS NULL AND (e.ENTDUSMD IS NOT NULL OR e.ENTDFCMD IS NOT NULL) THEN 1 ELSE 0 END) AS cargas_vacio_modificada
  FROM CRD.ENTD e
 WHERE EXISTS (SELECT 1 FROM CRD.PRTC p WHERE p.ENTDCDGO = e.ENTDCDGO)
   AND NOT (LENGTH(TRIM(e.ENTDNMID)) = 13 AND SUBSTR(TRIM(e.ENTDNMID), 3, 1) IN ('6', '9'));
```

## Bloque 3 — Recuperables desde EXTR (estado civil y sexo)

Ficha vacía y EXTR con dato, por la cédula trimeada. La columna `_modificada` es el subconjunto con modificación
registrada: son los candidatos más probables de haber sido borrados por el defecto.

```sql
SELECT 'BLOQUE 3 - recuperables desde EXTR' AS bloque,
       SUM(CASE WHEN e.ESCVCDGO IS NULL AND TRIM(x.EXTRESCV) IS NOT NULL THEN 1 ELSE 0 END) AS estado_civil_recuperable,
       SUM(CASE WHEN e.ESCVCDGO IS NULL AND TRIM(x.EXTRESCV) IS NOT NULL
                 AND (e.ENTDUSMD IS NOT NULL OR e.ENTDFCMD IS NOT NULL) THEN 1 ELSE 0 END)   AS estado_civil_recuperable_modificada,
       SUM(CASE WHEN e.ENTDSEXO IS NULL AND TRIM(x.EXTRGNRO) IS NOT NULL THEN 1 ELSE 0 END) AS sexo_recuperable,
       SUM(CASE WHEN e.ENTDSEXO IS NULL AND TRIM(x.EXTRGNRO) IS NOT NULL
                 AND (e.ENTDUSMD IS NOT NULL OR e.ENTDFCMD IS NOT NULL) THEN 1 ELSE 0 END)   AS sexo_recuperable_modificada,
       SUM(CASE WHEN e.ESCVCDGO IS NULL AND TRIM(x.EXTRESCV) IS NULL THEN 1 ELSE 0 END)     AS estado_civil_sin_respaldo,
       SUM(CASE WHEN e.ENTDSEXO IS NULL AND TRIM(x.EXTRGNRO) IS NULL THEN 1 ELSE 0 END)     AS sexo_sin_respaldo
  FROM CRD.ENTD e
  JOIN CRD.EXTR x ON TRIM(x.EXTRCDLA) = TRIM(e.ENTDNMID)
 WHERE EXISTS (SELECT 1 FROM CRD.PRTC p WHERE p.ENTDCDGO = e.ENTDCDGO)
   AND NOT (LENGTH(TRIM(e.ENTDNMID)) = 13 AND SUBSTR(TRIM(e.ENTDNMID), 3, 1) IN ('6', '9'));
```

```sql
-- Partícipes sin ninguna fila en EXTR: para ellos no hay respaldo de ningún campo.
SELECT 'BLOQUE 3b - sin EXTR' AS bloque, COUNT(*) AS participes_sin_extr
  FROM CRD.ENTD e
 WHERE EXISTS (SELECT 1 FROM CRD.PRTC p WHERE p.ENTDCDGO = e.ENTDCDGO)
   AND NOT (LENGTH(TRIM(e.ENTDNMID)) = 13 AND SUBSTR(TRIM(e.ENTDNMID), 3, 1) IN ('6', '9'))
   AND NOT EXISTS (SELECT 1 FROM CRD.EXTR x WHERE TRIM(x.EXTRCDLA) = TRIM(e.ENTDNMID));
```

## Bloque 4 — Valores de EXTR que habría que traducir si se recupera

Para que la recuperación, si se decide, sepa qué textos de EXTR mapear al catálogo `CRD.ESCV` y a M/F. Solo valores
de catálogo, sin personas.

```sql
SELECT 'BLOQUE 4a - estado civil EXTR (ficha vacia)' AS bloque, UPPER(TRIM(x.EXTRESCV)) AS valor_extr, COUNT(*) AS cantidad
  FROM CRD.ENTD e
  JOIN CRD.EXTR x ON TRIM(x.EXTRCDLA) = TRIM(e.ENTDNMID)
 WHERE e.ESCVCDGO IS NULL AND TRIM(x.EXTRESCV) IS NOT NULL
   AND EXISTS (SELECT 1 FROM CRD.PRTC p WHERE p.ENTDCDGO = e.ENTDCDGO)
 GROUP BY UPPER(TRIM(x.EXTRESCV))
 ORDER BY 3 DESC;
```

```sql
SELECT 'BLOQUE 4b - genero EXTR (ficha vacia)' AS bloque, UPPER(TRIM(x.EXTRGNRO)) AS valor_extr, COUNT(*) AS cantidad
  FROM CRD.ENTD e
  JOIN CRD.EXTR x ON TRIM(x.EXTRCDLA) = TRIM(e.ENTDNMID)
 WHERE e.ENTDSEXO IS NULL AND TRIM(x.EXTRGNRO) IS NOT NULL
   AND EXISTS (SELECT 1 FROM CRD.PRTC p WHERE p.ENTDCDGO = e.ENTDCDGO)
 GROUP BY UPPER(TRIM(x.EXTRGNRO))
 ORDER BY 3 DESC;
```

```sql
SELECT 'BLOQUE 4c - catalogo CRD.ESCV' AS bloque, ESCVCDGO, ESCVNMBR, ESCVIDST
  FROM CRD.ESCV
 ORDER BY ESCVCDGO;
```

## Lo que hay que mandar de vuelta
Las salidas de todos los bloques. Con ellas se decide si se escribe una recuperación de estado civil y sexo desde
EXTR (un `UPDATE` con respaldo, controles y reverso, que sería un script aparte) y qué se hace con el rol petro y las
cargas, que no tienen respaldo.

> Si alguna columna no existe, la consulta falla con ORA-00904. Los nombres se verificaron el 2026-11-28 contra las
> entidades `Entidad`, `Exter`, `Participe` y `EstadoCivil`. Si aun así falla, avisar al árbitro del equipo 2.
