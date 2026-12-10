package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.basico.util.EntityService;
import com.saa.model.crd.HistorialSueldo;

import jakarta.ejb.Local;

@Local
public interface HistorialSueldoService extends EntityService<HistorialSueldo>{

    /**
     * G42 — Aporte Personal: SUM(montoCesantia + montoJubilacion) por entidad
     * con estado = 99. Retorna Object[]{Long codigoEntidad, Double suma}
     */
    List<Object[]> selectSumaAportePersonalPorEntidad(java.time.LocalDateTime fechaCorte) throws Throwable;

    /**
     * UN solo punto para crear el historial de sueldo vigente (CRD.HSTR estado 99) que lee el archivo Petro con el rubro 242 en 0 (misma
     * regla del script 468). Exige que la entidad tenga partícipe con remuneración unificada > 0 y que haya al menos un porcentaje > 0
     * (IncomeException con mensaje claro si no). Si ya existe un HSTR estado 99 NO lo toca y devuelve null; si no, lo crea (sueldo,
     * porcentajes jubilación/cesantía, montos = sueldo × % / 100 a 2 decimales, adicional 0, usuario y fecha) y lo devuelve.
     */
    /**
     * Igual criterio que {@link #crearVigenteSiFalta} pero SIN lanzar: devuelve null si no hay nada que impedir (o si ya existe el historial vigente, que no
     * se toca) o el texto del motivo por el que no se podría crear. Para quien no debe provocar una IncomeException (que es @ApplicationException con
     * rollback: al cruzar el límite del EJB marcaría la transacción del llamador como rollback-only aunque la atrape).
     */
    String motivoNoCreable(Long idEntidad, Double porcentajeJubilacion, Double porcentajeCesantia) throws Throwable;

    HistorialSueldo crearVigenteSiFalta(Long idEntidad, Double porcentajeJubilacion, Double porcentajeCesantia, String usuario) throws Throwable;

}
