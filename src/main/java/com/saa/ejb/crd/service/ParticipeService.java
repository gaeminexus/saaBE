package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.basico.util.EntityService;
import com.saa.model.crd.Participe;

import jakarta.ejb.Local;

@Local
public interface ParticipeService extends EntityService<Participe> {

    /**
     * Recupera el partícipe asociado a una entidad específica.
     * @param codigoEntidad : Código de la entidad
     * @return : Listado de partícipes
     * @throws Throwable : Excepcion
     */
    List<Participe> selectByEntidad(Long codigoEntidad) throws Throwable;

    /**
     * Igual que {@link #saveSingle(Participe)}, pero además sella
     * {@code EntidadService.sellarActualizacion} sobre ENTD en la misma transacción
     * (pedido 9, pantalla de actualización de datos del partícipe).
     *
     * @param participe : Participe a guardar
     * @param usuario   : Usuario que hace el cambio (puede ser null)
     * @throws Throwable : Excepcion
     */
    Participe saveSingle(Participe participe, String usuario) throws Throwable;

    /**
     * L-4 — Guardado de la FICHA ({@code POST/PUT /prtc}): valida el tipo de partícipe y la fecha de ingreso al fondo y,
     * además, los datos personales obligatorios de su entidad (los del cuerpo si la trae completa; si no, los de la base por
     * {@code participe.getEntidad().getCodigo()}); después llama a {@link #saveSingle(Participe, String)}. Los procesos
     * internos siguen usando {@code saveSingle}.
     *
     * @param participe : Participe a guardar
     * @param usuario   : Usuario que hace el cambio
     * @return : Participe guardado
     * @throws com.saa.ejb.crd.util.DatosObligatoriosParticipeException : faltan datos obligatorios (400)
     * @throws Throwable : Excepcion
     */
    Participe saveFicha(Participe participe, String usuario) throws Throwable;
}
