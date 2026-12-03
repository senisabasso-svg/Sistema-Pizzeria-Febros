# Veredicto pre-producción — Almacenes-branch

Fecha: 2026-12-03  
Stress: `qa-tests/src/ProdReadyStressQa.java`  
Log: `qa-reports/PROD_READY_STRESS.txt`

## Resultado stress

**PASS=106 · FAIL=0**

- 10 vendedores creados
- 10 cajas (una por vendedor), 200 ventas c/u = **2000 ventas**
- Mix EFECTIVO / TARJETA / TRANSFERENCIA
- Arqueo por caja: efectivo/tarjeta/transf y esperado coinciden
- Cierre deja estado `CERRADA` y vendedor correcto
- Producto crear → modificar precio/nombre → vender por transferencia OK
- Informes por caja/vendedor: totales correctos (`$20000` por turno)

## Fixes aplicados en esta pasada (bloqueantes)

1. Cobro bloqueado si no hay caja `ABIERTA`
2. Anti doble-click en cobro (`cobrando`)
3. `-Dproyectomago.db.path` en `conection` (ruta DB explícita)

## Riesgos residuales (no rompen el stress, sí conviene saber)

- Cantidad spinner: bordes `0/neg/1.5` (suite vieja B1)
- Precio $0 permitido al crear producto (B2)
- PIN admin sin lockout tras muchos intentos (B12)
- Donut de informes puede truncar leyenda con poca altura (A11)
- Stress de datos vía SQL (misma lógica de arqueo); no cubre cada click de Swing

## Veredicto

**Datos + caja + pagos + informes por vendedor: listo para commit/producción.**  
Recomendación: commitear Almacenes-branch y, si el cliente es estricto, planear follow-up de B1/B2/B12.
