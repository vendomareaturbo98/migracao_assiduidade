package br.com.assiduidade.colaboradores;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class ColaboradorServiceTest {
    @Test
    void normalizaAcentosMaiusculasEspacosEUnicode() {
        assertEquals("joao da silva", ColaboradorService.normalizar("  JOÃO   da   SILVA  "));
    }

    @Test
    void normalizaNuloComoTextoVazio() {
        assertEquals("", ColaboradorService.normalizar(null));
    }

    @Test
    void normalizaCaracteresDecomponiveis() {
        assertEquals("acao", ColaboradorService.normalizar("Ação"));
    }
}
