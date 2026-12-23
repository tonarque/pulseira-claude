package io.github.tonarque.pulseira

import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NutricaoTest {
    private val adulto = Perfil(1996, Sexo.MASCULINO, 175, 90.0, Rotina.LEVE)
    private fun meta(p: Perfil) = Nutricao.meta(p, 2026)

    @Test fun contaConferidaNaMao() {
        // 10*90 + 6,25*175 - 5*30 + 5 = 1848,75; x 1,375 = 2542
        assertEquals(1848.75, Nutricao.repouso(adulto, 2026)!!, 0.01)
        assertEquals(2550, meta(adulto.copy(objetivo = Objetivo.MANTER)).kcal)
        assertEquals(2050, meta(adulto.copy(objetivo = Objetivo.PERDER)).kcal)
        assertEquals(2800, meta(adulto.copy(objetivo = Objetivo.GANHAR)).kcal)
    }

    @Test fun nuncaFicaAbaixoDoRepouso() {
        for (peso in 60..160 step 5) for (altura in 145..195 step 10) for (ano in 1940..2006 step 11) for (s in Sexo.entries) for (r in Rotina.entries) {
            val p = Perfil(ano, s, altura, peso.toDouble(), r, objetivo = Objetivo.PERDER)
            val k = meta(p).kcal ?: continue
            val repouso = Nutricao.repouso(p, 2026)!!
            val gasto = repouso * r.fator
            assertTrue("$p deu $k", k >= repouso - 25 && k <= gasto + 25 && (k >= 1200 || k >= gasto - 25))
            if (2026 - ano >= 65) assertTrue("idoso sem reducao", k >= gasto - 25)
        }
    }

    @Test fun semNumerosQuandoPedeProfissional() {
        listOf(Condicao.GESTANTE, Condicao.RINS, Condicao.DIABETES, Condicao.TRANSTORNO).forEach {
            val m = meta(adulto.copy(condicoes = setOf(it)))
            assertNull(it.name, m.kcal)
            assertNotNull(m.aviso)
        }
        assertNull(meta(adulto.copy(nascimento = 2010)).kcal)
        assertNull("abaixo do peso", meta(adulto.copy(peso = 50.0, objetivo = Objetivo.PERDER)).kcal)
        assertTrue(meta(adulto.copy(condicoes = setOf(Condicao.TRANSTORNO))).let { it.esconderCalorias && Nutricao.passos(it).isEmpty() })
    }

    @Test fun pesoNaFaixaNaoGanhaMetaDePerda() {
        val m = meta(adulto.copy(peso = 70.0, objetivo = Objetivo.PERDER))
        assertEquals(meta(adulto.copy(peso = 70.0, objetivo = Objetivo.MANTER)).kcal, m.kcal)
        assertNotNull(m.aviso)
    }

    @Test fun planoAvancaENaoVolta() {
        fun dias(vararg refeicoes: Int) = refeicoes.mapIndexed { i, r -> DiaNutricional(LocalDate.of(2026, 12, 1).plusDays(i.toLong()), refeicoes = r) }
        val m = meta(adulto)
        assertEquals(listOf(true, false, false, false), Nutricao.plano(m, dias(3, 3, 3, 0)).map { it.atual })
        assertEquals(listOf(false, true, false, false), Nutricao.plano(m, dias(3, 3, 0, 3, 3, 3, 0, 0, 0, 0, 0, 0, 0, 0)).map { it.atual })
    }

    @Test fun buscaNaTabela() {
        val a = File("src/main/assets/alimentos.tsv").useLines { Alimentos(it) }
        assertTrue(a.quantos > 550)
        assertEquals("Pão, trigo, francês", a.buscar("pao frances").first().nome)
        assertTrue(a.buscar("feijao carioca").first().nome.contains("cozido"))
        assertTrue(a.buscar("xyzabc").isEmpty() && a.buscar(" ").isEmpty())
        assertEquals(a.por(1)!!.kcal * 1.5, a.por(1)!!.porcao(150).kcal, 0.001)
    }

    @Test fun perfilVaiEVolta() {
        val p = adulto.copy(condicoes = setOf(Condicao.PRESSAO), remedios = "losartana", limitesDoMedico = Limites(130, 35, 88))
        assertEquals(p, Perfil.ler(p.json().toString()))
        assertEquals(Perfil(), Perfil.ler("lixo"))
        assertEquals(Perfil(), Perfil.ler(null))
    }
}
