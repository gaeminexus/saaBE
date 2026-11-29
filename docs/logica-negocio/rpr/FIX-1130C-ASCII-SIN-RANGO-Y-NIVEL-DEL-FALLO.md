# Fix prod-1130c — la regla ASCII de las G sin rango de regex, y el fallo técnico con el nivel de su regla

**Equipo 2 (`omen-saa-2`), 2026-11-29.** Pedido de `omen-saa-1-arb`, defecto bloqueante de la regresión de prod-1130b
(medido por el cuadre en un ambiente aislado, base de julio v9, EAR de `ear/prod-1130b` 518196ca).
Rama `omen2-fix-prod1130c`, base **`origin/ear/prod-1130b` (518196ca)**, no `ear/siguiente`. La integra `omen-saa-1-arb` en `ear/prod-1130c`.

## 1. El defecto
- `ValidacionEstructurasGServiceImpl.reglasN11` (e), ~l.558, arma `REGEXP_LIKE(x.col, '[^ -~]')`.
- El WildFly arranca con `-Duser.language=es`, así que la sesión JDBC queda con `NLS_SORT=SPANISH`. Con una ordenación
  lingüística, Oracle rechaza el **rango** `' '-'~'` del regex con **ORA-12728** (rango inválido). Con `BINARY` funciona.
  Producción arranca con el mismo idioma.
- `ejecutaRegla` atrapa el fallo y lo convierte en `noSePudoEvaluar`, que **siempre** es ERROR: 26 errores (uno por
  estructura y columna), la ejecución queda en estado 4 y, con el candado encendido, ningún mes cierra. Pasa aunque
  `saa.rpr.gSoloAscii` esté apagada, porque el nivel de la regla no llega al fallo técnico.

## 2. Corrección (a): una condición sin rango, igual a `'[^ -~]'` en BINARY
Una sola utilidad, `com.saa.ejb.rpr.util.CondicionAscii.fueraDeAscii(String columna)`, que devuelve el SQL:

```sql
(ASCIISTR(REPLACE(col, '\')) <> REPLACE(col, '\') OR REGEXP_LIKE(col, '[[:cntrl:]]'))
```

Por qué da lo mismo que `'[^ -~]'` (fuera de 0x20–0x7E):
- **≥ 0x80** (tildes, Ñ, `º`, `´`, `�`): `ASCIISTR` los convierte a `\XXXX`, y el texto cambia. No depende del juego
  de caracteres de la base, a diferencia de `LENGTHB <> LENGTH` (que en una base de un byte no ve nada).
- **La barra invertida** (`\`, 0x5C) es ASCII imprimible, pero `ASCIISTR` también la convierte a `\005C`. Por eso se
  quita con `REPLACE(col, '\')` antes de comparar. Un texto que sea **solo** barras queda `NULL <> NULL`, que no es
  verdadero: correcto, porque es ASCII.
- **0x00–0x1F** (incluido el tabulador) **y 0x7F**: `ASCIISTR` los deja igual. Los marca `[[:cntrl:]]`, que es una
  **clase**, no un rango, y no depende de `NLS_SORT`.
- `NULL` en la columna: ninguna de las dos partes es verdadera. Igual que el regex de hoy.

Descartado: cambiar `NLS_SORT` con `ALTER SESSION` dentro de `doWork`. La conexión es del pool y la comparten Jasper y
las demás transacciones; un cambio de sesión que no se restaure bien cambia el orden de otras consultas.

La usa la regla (e) de `reglasN11` en lugar del `REGEXP_LIKE` literal. **Nada más del archivo cambia** en este punto.

## 3. Corrección (b): el fallo técnico de una regla toma el nivel de esa regla
- `noSePudoEvaluar` recibe el **nivel**. Una regla ADVERTENCIA que no se puede evaluar da una ADVERTENCIA «la regla X no
  se pudo evaluar: …», que no deja la ejecución en 4. Una regla ERROR sigue dando ERROR, como hoy.
- Cada llamada pasa el nivel que corresponde:

  | Lugar | Nivel |
  |---|---|
  | `ejecutaRegla`: el `catch` y el «SQL mal armado» | el `nivel` de la regla |
  | ~l.140, conteo G48 contra el mes anterior (su observación es ADVERTENCIA) | ADVERTENCIA |
  | ~l.212, registros declarados contra filas (ERROR) | ERROR |
  | ~l.439, columnas de la tabla para la regla (a) de L-3 (ERROR) | ERROR |
  | ~l.548, columnas de la tabla para la regla ASCII | `nivelAscii` |
  | cualquier otra que aparezca | la de la regla que no se evaluó |

- Se actualiza el JavaDoc de `noSePudoEvaluar` y de `ejecutaRegla`, que hoy dicen «siempre ERROR».

## 4. Pruebas
- **`ValidacionSqlPruebas`** (sin framework, la del fix anterior), casos nuevos:
  - La condición de `CondicionAscii` no tiene `'[^ -~]'` ni ningún `-` dentro de corchetes. Tiene `ASCIISTR`,
    `REPLACE(..., '\')` y `[[:cntrl:]]`, y sus paréntesis están balanceados.
  - El SQL de la regla ASCII que arma `reglasN11` usa esa condición. Se prueba por el mismo camino que las demás
    pruebas del archivo, sin base.
  - `noSePudoEvaluar` con ADVERTENCIA da ADVERTENCIA, y con ERROR da ERROR.
  - Una regla ADVERTENCIA cuyo SQL está mal armado agrega una ADVERTENCIA, no un ERROR.
- **Contra Oracle, solo con literales `FROM dual`** (sin tablas, sin datos). Solo si hay una base local de desarrollo
  (Oracle XE de la OMEN). **Nunca** 8080, 8180, CUADRE ni producción.
  - `ALTER SESSION SET NLS_SORT=SPANISH` y `NLS_COMP=LINGUISTIC`.
  - Comprobar que `REGEXP_LIKE('A', '[^ -~]')` da ORA-12728: así se reproduce el defecto.
  - Comprobar que la condición nueva no falla y que da **verdadero** para `'MUÑOZ'`, `'A'||CHR(9)||'B'`, `CHR(127)` y
    `'º'`, y **falso** para `'MUNOZ'`, `'A\B'`, `'\'`, `' ~!'` y `NULL`.
  - Lo mismo con `NLS_SORT=BINARY`, con el mismo resultado.
  - Esta salida va en el reporte.
- `mvn -o -q compile`. Suites del equipo 2 en verde: `fix1130`, `l5`, `l6`, `n11`, `n7`, `n10`, `n8` y `c46`.

## 5. Después: `ear/siguiente` también lo tiene
En `ear/siguiente`, `rpr/util/TransliteracionAscii.java` (~l.77, de la rama de tildes) usa el mismo
`REGEXP_LIKE(col, '[^ -~]')` en el `WHERE` del `UPDATE`. Encendida `saa.rpr.gTransliterarAscii`, fallaría igual. No
está en prod-1130b. Lo corrige un segundo commit del equipo 2, en una rama desde `origin/ear/siguiente` con este fix
mezclado: `TransliteracionAscii` usa `CondicionAscii.fueraDeAscii` y se ajusta `TransliteracionAsciiPruebas` (l.72).

## 6. Pendiente de medir en Oracle: la condición con literales (para el cuadre, en su ambiente aislado)
El BE no la pudo correr: la XE local de la OMEN no estaba levantada. Las pruebas de Java solo validan el **texto** del
SQL. Es solo lectura: `FROM dual`, sin tablas ni datos.

```sql
ALTER SESSION SET NLS_SORT = SPANISH;
ALTER SESSION SET NLS_COMP = LINGUISTIC;
```
```sql
SELECT 'viejo' AS caso FROM dual WHERE REGEXP_LIKE('A', '[^ -~]');
```
Esperado: **ORA-12728**. Así se reproduce el defecto.

```sql
SELECT t.caso, t.esperado,
       CASE WHEN (ASCIISTR(REPLACE(t.v, '\')) <> REPLACE(t.v, '\') OR REGEXP_LIKE(t.v, '[[:cntrl:]]')) THEN 'S' ELSE 'N' END AS obtenido
  FROM (SELECT 'enie'   caso, 'S' esperado, TO_CHAR(UNISTR('MU\00D1OZ')) v FROM dual UNION ALL
        SELECT 'tab',         'S', 'A' || CHR(9) || 'B'          FROM dual UNION ALL
        SELECT 'del',         'S', CHR(127)                      FROM dual UNION ALL
        SELECT 'ordinal',     'S', TO_CHAR(UNISTR('N\00BA 5'))            FROM dual UNION ALL
        SELECT 'ascii',       'N', 'MUNOZ'                       FROM dual UNION ALL
        SELECT 'barra',       'N', 'A\B'                         FROM dual UNION ALL
        SELECT 'solo barra',  'N', '\'                           FROM dual UNION ALL
        SELECT 'bordes',      'N', ' ~!'                         FROM dual UNION ALL
        SELECT 'nulo',        'N', NULL                          FROM dual) t;
```
Esperado: sin error, y `obtenido = esperado` en las nueve filas. Después se repite con `NLS_SORT = BINARY` y
`NLS_COMP = BINARY`, y tiene que dar lo mismo.

- **Corregido el 2026-11-29.** La primera versión daba **ORA-12704** (*character set mismatch*). `UNISTR` devuelve
  NVARCHAR2, que no se mezcla dentro del `UNION ALL` con las demás filas, que son VARCHAR2. Por eso cada `UNISTR` va
  envuelto en `TO_CHAR(...)`.
- **El cuadre la corrió en su ambiente aislado:** la condición de la aplicación dio lo mismo en SPANISH/LINGUISTIC y en
  BINARY. El error era solo del SELECT de prueba: la aplicación no usa `UNISTR`.
