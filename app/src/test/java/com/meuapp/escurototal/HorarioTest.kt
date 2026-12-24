package com.meuapp.escurototal

import org.junit.Assert.*
import org.junit.Test

class HorarioTest {
    @Test fun viraANoite() {
        val i = 20 * 60; val f = 6 * 60
        assertTrue(Horario.dentro(i, i, f))
        assertTrue(Horario.dentro(0, i, f))
        assertTrue(Horario.dentro(f - 1, i, f))
        assertFalse(Horario.dentro(f, i, f))
        assertFalse(Horario.dentro(12 * 60, i, f))
    }
    @Test fun mesmoDia() {
        assertTrue(Horario.dentro(600, 540, 660))
        assertFalse(Horario.dentro(660, 540, 660))
        assertFalse(Horario.dentro(600, 600, 600))
    }
    @Test fun proximoSempreNoFuturo() {
        val agora = System.currentTimeMillis()
        for (m in 0 until 1440 step 7) {
            val p = Horario.proximo(agora, m)
            assertTrue(p > agora && p - agora <= 25 * 3600_000L)
        }
    }
}
