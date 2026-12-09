# Diagnósticos de 1.4.02 contra 1.4.99.05 (noviembre 2026)

Consultas de solo lectura que se usaron para explicar la diferencia entre el interés por cobrar (1.4.02) y su
provisión (1.4.99.05) al cierre de noviembre de 2026, y para encontrar qué procesos la originan.

- `correr-diagnosticos.ps1` corre cada `DIAG*.sql` en SQL*Plus dentro del contenedor de Oracle y deja la salida en
  un `.txt` con el mismo nombre. Se niega a correr un archivo con sentencias de escritura y cierra con `ROLLBACK`.
- La conexión no está en el repositorio: se pasa con `-Conexion` o con la variable `SAA_DIAG_CONEXION`.
- Con `powershell -File` se pasa un solo archivo por llamada en `-Archivos`; sin `-Archivos` corre todos.
- Las salidas `.txt` no se suben: pueden traer glosas con datos de partícipes.

| Archivo | Qué mide |
|---|---|
| `DIAG_1402_VS_149905_30NOV2026.sql`, `DIAG2_…` | Saldo contable contra el libro de intereses, por tipo de préstamo |
| `DIAG3_…` | Cuenta puente del neteo de planillas |
| `DIAG4_…`, `DIAG5_…` | Movimiento de las dos cuentas por clase de asiento y por mes, y los ajustes manuales |
| `DIAG6_…`, `DIAG7_…`, `DIAG9_…` | Atribución de la diferencia por proceso de origen |
| `DIAG8_…`, `DIAG11_…`, `DIAG14_…` | Objetivo del paso ⑭ contra la conciliación del cuadre, en interés y en mora |
| `DIAG10_…`, `DIAG12_…` | Pagos con aportes sin reverso de provisión |
| `DIAG13_…`, `DIAG16_…` | Asiento del devengo contra el libro de movimientos |
| `DIAG15_…` | Cuotas provisionadas después de pagadas |
| `DIAG17_…` | Por qué el asiento del ④ de octubre y noviembre suma más que el libro MVIC 11 (ANCC contra líneas contra libro, MVIC de la corrida en otro asiento, huecos, cuota por cuota) |
| `DIAG18_…` | Pagos con aportes del 13-nov y del 1 al 3-dic: el reverso medido por evento y cuota, y el saldo de provisión al día del pago |
| `DIAG19_…` | El ④ contra el libro MVIC 11: momento de grabación y origen de las filas, por tipo, por mes de vencimiento |
