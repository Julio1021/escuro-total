package com.meuapp.escurototal

import java.util.Calendar

/** Contas do horário automático. Início e fim em minutos desde a meia-noite. */
object Horario {
    fun dentro(agora: Int, inicio: Int, fim: Int): Boolean = when {
        inicio == fim -> false
        inicio < fim -> agora in inicio until fim
        else -> agora >= inicio || agora < fim
    }

    /** Próximo momento (em ms) em que o relógio marca [minuto], sempre depois de [agora]. */
    fun proximo(agora: Long, minuto: Int): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = agora
        c.set(Calendar.HOUR_OF_DAY, minuto / 60)
        c.set(Calendar.MINUTE, minuto % 60)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        if (c.timeInMillis <= agora) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    fun minutoDe(ms: Long): Int {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    fun texto(minuto: Int) = "%02d:%02d".format(minuto / 60, minuto % 60)
}
