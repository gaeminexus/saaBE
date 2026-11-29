# e2-116 — Cuántos nombres tienen tildes o eñes rotas (solo lectura)

**Equipo 2, 2026-11-28.** Diseño: `general/TILDES-DATOS-CORRECTOS-G-EN-ASCII.md` §2.
- Solo lectura; los `.sql` son puros.
- **Sin nombres ni cédulas:** solo conteos y códigos.
- Los caracteres van con `UNISTR`, así la consulta no depende de la codificación del cliente.

Patrones que cuenta cada consulta:
- **`roto_utf8`**: contiene `Ã` (U+00C3) seguido de cualquier carácter. Es UTF-8 leído como Latin-1, como en «MUÃ‘OZ».
  Se **puede** reparar.
- **`reemplazo`**: contiene `�` (U+FFFD). El carácter original se perdió; **no** se repara desde el texto.
- **`interrogacion`**: un `?` entre dos letras, como en «MU?OZ». Es el mismo caso perdido, pero con otro cliente.
- **`correctas`**: trae alguna Ñ/ñ o vocal con tilde bien escrita. Es solo para ver la proporción.

## Bloque 1 — CRD.ENTD (ficha del partícipe)

```sql
SELECT 'BLOQUE 1 - ENTD' AS bloque,
       COUNT(*) AS total,
       SUM(CASE WHEN INSTR(ENTDRZNS, UNISTR('\00C3')) > 0 OR INSTR(ENTDNMCM, UNISTR('\00C3')) > 0 THEN 1 ELSE 0 END) AS roto_utf8,
       SUM(CASE WHEN INSTR(ENTDRZNS, UNISTR('\FFFD')) > 0 OR INSTR(ENTDNMCM, UNISTR('\FFFD')) > 0 THEN 1 ELSE 0 END) AS reemplazo,
       SUM(CASE WHEN REGEXP_LIKE(ENTDRZNS, '[[:alpha:]]\?[[:alpha:]]') OR REGEXP_LIKE(ENTDNMCM, '[[:alpha:]]\?[[:alpha:]]') THEN 1 ELSE 0 END) AS interrogacion,
       SUM(CASE WHEN REGEXP_LIKE(ENTDRZNS, '[' || UNISTR('\00D1\00F1\00C1\00C9\00CD\00D3\00DA\00E1\00E9\00ED\00F3\00FA') || ']') THEN 1 ELSE 0 END) AS correctas
  FROM CRD.ENTD;
```

## Bloque 2 — CRD.EXTR

```sql
SELECT 'BLOQUE 2 - EXTR' AS bloque,
       COUNT(*) AS total,
       SUM(CASE WHEN INSTR(EXTRNMBR, UNISTR('\00C3')) > 0 THEN 1 ELSE 0 END) AS roto_utf8,
       SUM(CASE WHEN INSTR(EXTRNMBR, UNISTR('\FFFD')) > 0 THEN 1 ELSE 0 END) AS reemplazo,
       SUM(CASE WHEN REGEXP_LIKE(EXTRNMBR, '[[:alpha:]]\?[[:alpha:]]') THEN 1 ELSE 0 END) AS interrogacion,
       SUM(CASE WHEN REGEXP_LIKE(EXTRNMBR, '[' || UNISTR('\00D1\00F1\00C1\00C9\00CD\00D3\00DA\00E1\00E9\00ED\00F3\00FA') || ']') THEN 1 ELSE 0 END) AS correctas
  FROM CRD.EXTR;
```

## Bloque 3 — TSR.TTLR (proveedores y clientes)

```sql
SELECT 'BLOQUE 3 - TTLR' AS bloque,
       COUNT(*) AS total,
       SUM(CASE WHEN INSTR(TTLRNMBR, UNISTR('\00C3')) > 0 OR INSTR(TTLRAPLL, UNISTR('\00C3')) > 0 OR INSTR(TTLRRZSC, UNISTR('\00C3')) > 0 THEN 1 ELSE 0 END) AS roto_utf8,
       SUM(CASE WHEN INSTR(TTLRNMBR, UNISTR('\FFFD')) > 0 OR INSTR(TTLRAPLL, UNISTR('\FFFD')) > 0 OR INSTR(TTLRRZSC, UNISTR('\FFFD')) > 0 THEN 1 ELSE 0 END) AS reemplazo,
       SUM(CASE WHEN REGEXP_LIKE(TTLRNMBR, '[[:alpha:]]\?[[:alpha:]]') OR REGEXP_LIKE(TTLRAPLL, '[[:alpha:]]\?[[:alpha:]]')
                 OR REGEXP_LIKE(TTLRRZSC, '[[:alpha:]]\?[[:alpha:]]') THEN 1 ELSE 0 END) AS interrogacion
  FROM TSR.TTLR;
```

## Bloque 4 — Las dos letras que siguen a `Ã` en ENTD (para armar el `e2-117`)
Dice qué secuencias rotas hay que reemplazar. Solo muestra el par de caracteres y su código, sin el nombre.

```sql
SELECT 'BLOQUE 4 - secuencias ENTD' AS bloque,
       SUBSTR(ENTDRZNS, INSTR(ENTDRZNS, UNISTR('\00C3')), 2) AS secuencia,
       ASCIISTR(SUBSTR(ENTDRZNS, INSTR(ENTDRZNS, UNISTR('\00C3')), 2)) AS codigo,
       COUNT(*) AS cantidad
  FROM CRD.ENTD
 WHERE INSTR(ENTDRZNS, UNISTR('\00C3')) > 0
 GROUP BY SUBSTR(ENTDRZNS, INSTR(ENTDRZNS, UNISTR('\00C3')), 2), ASCIISTR(SUBSTR(ENTDRZNS, INSTR(ENTDRZNS, UNISTR('\00C3')), 2))
 ORDER BY 4 DESC;
```

## Bloque 5 — Los `�` de ENTD que se podrían rescatar desde EXTR

```sql
SELECT 'BLOQUE 5 - ENTD con reemplazo y EXTR sano' AS bloque, COUNT(*) AS rescatables
  FROM CRD.ENTD e
  JOIN CRD.EXTR x ON TRIM(x.EXTRCDLA) = TRIM(e.ENTDNMID)
 WHERE INSTR(e.ENTDRZNS, UNISTR('\FFFD')) > 0
   AND INSTR(x.EXTRNMBR, UNISTR('\FFFD')) = 0 AND INSTR(x.EXTRNMBR, UNISTR('\00C3')) = 0;
```

## Bloque 6 — Juego de caracteres de la base (informativo)

```sql
SELECT 'BLOQUE 6 - charset' AS bloque, parameter, value
  FROM nls_database_parameters
 WHERE parameter IN ('NLS_CHARACTERSET', 'NLS_NCHAR_CHARACTERSET');
```

## Lo que hay que mandar de vuelta
La salida de todos los bloques. Con ellos escribo el `e2-117`, que repara con respaldo, controles y reverso. Si
`roto_utf8`, `reemplazo` e `interrogacion` dan 0 en todo, no hace falta reparar nada: alcanzan la carga de Petro y el
ASCII de las G.
