package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.basico.util.EntityService;
import com.saa.model.crd.Exter;

import jakarta.ejb.Local;

@Local
public interface ExterService extends EntityService<Exter> {

    /**
     * Recupera el registro de Exter por cédula.
     * @param cedula : Número de identificación
     * @return : Listado (0 o 1 elemento)
     * @throws Throwable : Excepcion
     */
    List<Exter> selectByCedula(String cedula) throws Throwable;

    /**
     * L-4 — Guardado de la FICHA ({@code POST/PUT /extr}): recorta la cédula, valida su forma, los datos personales
     * obligatorios (si no es persona jurídica) y, en un alta, que no exista ya esa cédula (la cédula es la PK: un POST no
     * debe pisar una fila existente); después llama a {@link #saveSingle(Exter)}.
     *
     * @param exter  : Registro a guardar
     * @param esAlta : true en el POST, false en el PUT
     * @return : Registro guardado
     * @throws com.saa.ejb.crd.util.DatosObligatoriosParticipeException : faltan datos o la cédula no vale / ya existe (400)
     * @throws Throwable : Excepcion
     */
    Exter saveFicha(Exter exter, boolean esAlta) throws Throwable;
}
