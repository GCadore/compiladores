package compilador;

import java.util.ArrayList;
import java.util.List;
import java.util.Stack;

/**
 * Analisador semantico no estilo idiomatico do GALS (versao simplificada).
 *
 * Caracteristicas:
 *  - Interface unica com o sintatico: executeAction(int action, Token token).
 *  - NAO depende de modificacoes no Sintatico.java gerado pelo GALS.
 *  - Usa pilhas semanticas (pilhaTipos) para construir tipos durante o parse.
 *  - Cada acao faz UMA coisa - sem promocao de modalidade.
 *  - Listas de argumentos separadas por contexto (chamada/escreva/init).
 *
 * Mapeamento das acoes (ver gramatica.gals):
 *  #1  capturar tipo (em <tipo_base> e KEY_void)
 *  #2  declarar VARIAVEL
 *  #3  declarar FUNCAO (e abre escopo com #9 logo depois)
 *  #4  declarar PARAMETRO
 *  #5  declarar VARIAVEL no init do for
 *  #6  marcar ultimo simbolo como vetor
 *  #7  ID alvo de atribuicao
 *  #8  fim de atribuicao
 *  #9  abrir escopo
 *  #10 fechar escopo (bloco normal)
 *  #11 fechar escopo de funcao
 *  #12 empilhar fator
 *  #13..#20 operadores binarios
 *  #21 leia
 *  #22 return
 *  #23 chamada de funcao
 *  #24 adicionar argumento de chamada
 *  #25 descartar tipo (escreva, init de vetor)
 *  #26 validar bool (condicao)
 *  #27 validar int (indice)
 *  #28 ++/-- como sentenca
 */
public class Semantico implements Constants {

    // ===== Simbolo =======================================================
    public static class Simbolo {
        public String  tipo, nome;
        public int     escopo, posicao;
        public boolean usado, inicializado, avisadoNaoInicializado;
        public boolean isVariavel = true, isVetor, isRotina, isParametro;
        public int     numeroParametro;
    }

    // ===== Estado ========================================================
    public final List<Simbolo> tabelaSimbolos = new ArrayList<>();
    public final List<String>  avisos         = new ArrayList<>();

    // estado entre acoes
    private String tipo                 = "";
    private String tipoVariavelEsq      = "";
    private String variavelLadoEsquerdo = "";
    private String tipoFuncaoAtual      = "";
    private int    contadorParametros   = 0;

    // pilhas semanticas
    private final Stack<Integer>      pilhaTipos       = new Stack<>();
    private final List<Integer>       pilhaEscopo      = new ArrayList<>();
    // pilha de listas de tipos de argumentos (uma lista por chamada ativa)
    private final Stack<List<Integer>> pilhaArgumentos = new Stack<>();
    // pilha de nomes de funcao em chamada (suporta aninhamento)
    private final Stack<String>       pilhaNomesFuncao = new Stack<>();
    private int contadorGeradorEscopo = 0;

    // ===== Ciclo de vida =================================================
    public void iniciar() {
        tabelaSimbolos.clear();
        avisos.clear();
        pilhaTipos.clear();
        pilhaEscopo.clear();
        pilhaArgumentos.clear();
        pilhaNomesFuncao.clear();
        contadorGeradorEscopo = 0;
        pilhaEscopo.add(0); // escopo global
        tipo = ""; tipoVariavelEsq = ""; variavelLadoEsquerdo = "";
        tipoFuncaoAtual = "";
        contadorParametros = 0;
    }

    public void finalizar() {
        for (Simbolo s : tabelaSimbolos) {
            if (s.escopo == 0 && !s.isRotina && !s.usado) {
                avisos.add("Aviso: '" + s.nome + "' declarado e nao utilizado.");
            }
        }
    }

    public List<String> getWarnings() { return new ArrayList<>(avisos); }

    public Object[][] getSymbolTableData() {
        Object[][] d = new Object[tabelaSimbolos.size()][7];
        for (int i = 0; i < tabelaSimbolos.size(); i++) {
            Simbolo s = tabelaSimbolos.get(i);
            String mod = s.isRotina ? "funcao"
                    : s.isParametro ? "parametro"
                      : s.isVetor ? "vetor"
                        : "variavel";
            d[i][0] = s.nome;
            d[i][1] = s.tipo;
            d[i][2] = mod;
            d[i][3] = "escopo " + s.escopo;
            d[i][4] = s.posicao;
            d[i][5] = s.usado        ? "sim" : "nao";
            d[i][6] = s.inicializado ? "sim" : "nao";
        }
        return d;
    }

    // ===== Despacho =====================================================
    public void executeAction(int action, Token token) throws SemanticError {
        switch (action) {
            case  1: acao01_capturarTipo(token);          break;
            case  2: acao02_declararVariavel(token);      break;
            case  3: acao03_declararFuncao(token);        break;
            case  4: acao04_declararParametro(token);     break;
            case  5: acao05_declararVarFor(token);        break;
            case  6: acao06_marcarVetor();                break;
            case  7: acao07_idAlvoAtribuicao(token);      break;
            case  8: acao08_fimAtribuicao(token);         break;
            case  9: acao09_abrirEscopo();                break;
            case 10: acao10_fecharEscopo();               break;
            case 11: acao11_fecharEscopoFuncao();         break;
            case 12: acao12_empilharFator(token);         break;
            case 13: acaoOpBinario(compilador.tabela.LOG, "||",  token); break;
            case 14: acaoOpBinario(compilador.tabela.LOG, "&&",  token); break;
            case 15: acaoOpBinario(compilador.tabela.REL, "rel", token); break;
            case 16: acaoOpBinario(compilador.tabela.SUM, "+",   token); break;
            case 17: acaoOpBinario(compilador.tabela.SUB, "-",   token); break;
            case 18: acaoOpBinario(compilador.tabela.MUL, "*",   token); break;
            case 19: acaoOpBinario(compilador.tabela.DIV, "/",   token); break;
            case 20: acaoOpBinario(compilador.tabela.DIV, "%",   token); break;
            case 21: acao21_leia(token);                  break;
            case 22: acao22_return(token);                break;
            case 23: acao23_chamadaFuncao(token);         break;
            case 24: acao24_adicionarArgumento();         break;
            case 25: acao25_descartarTipo();              break;
            case 26: acao26_validarBool(token);           break;
            case 27: acao27_validarInt(token);            break;
            case 28: acao28_incDec(token);                break;
            case 29: acao29_abrirListaArgs();             break;
        }
    }

    // ===== DECLARACOES ===================================================

    /** #1 - Captura o tipo (KEY_int, KEY_float, ..., KEY_void). */
    private void acao01_capturarTipo(Token token) {
        this.tipo = token.getLexeme();
    }

    /** #2 - Declara VARIAVEL. */
    private void acao02_declararVariavel(Token token) throws SemanticError {
        Simbolo s = declararSimbolo(token);
        s.isVariavel = true;
        // guarda para possivel inicializacao na declaracao (= valor)
        this.tipoVariavelEsq      = s.tipo;
        this.variavelLadoEsquerdo = s.nome;
    }

    /** #3 - Declara FUNCAO. */
    private void acao03_declararFuncao(Token token) throws SemanticError {
        Simbolo s = declararSimbolo(token);
        s.isVariavel   = false;
        s.isRotina     = true;
        s.inicializado = true;
        s.usado        = true; // funcoes nao geram aviso de "nao usado"
        contadorParametros = 0;
        tipoFuncaoAtual    = s.tipo;
    }

    /** #4 - Declara PARAMETRO. */
    private void acao04_declararParametro(Token token) throws SemanticError {
        Simbolo s = declararSimbolo(token);
        s.isVariavel   = false;
        s.isParametro  = true;
        s.inicializado = true;
        s.usado        = true; // parametros nao geram aviso de "nao usado"
        contadorParametros++;
        s.numeroParametro = contadorParametros;
    }

    /** #5 - Declara VARIAVEL no init do for. */
    private void acao05_declararVarFor(Token token) throws SemanticError {
        Simbolo s = declararSimbolo(token);
        s.isVariavel = true;
        this.tipoVariavelEsq      = s.tipo;
        this.variavelLadoEsquerdo = s.nome;
    }

    /** #6 - Marca o ultimo simbolo declarado como vetor. */
    private void acao06_marcarVetor() {
        if (tabelaSimbolos.isEmpty()) return;
        Simbolo s = tabelaSimbolos.get(tabelaSimbolos.size() - 1);
        s.isVetor      = true;
        s.isVariavel   = false;
        s.inicializado = true;
    }

    // ===== ATRIBUICAO ====================================================

    /** #7 - ID lado esquerdo de atribuicao (deve existir). */
    private void acao07_idAlvoAtribuicao(Token token) throws SemanticError {
        String nome = token.getLexeme();
        Simbolo s = encontrarVariavelAtiva(nome);
        if (s == null) {
            throw new SemanticError("'" + nome + "' nao declarado",
                    token.getPosition());
        }
        if (s.isRotina) {
            // chamada de funcao como sentenca: foo(); - empilha o nome
            // para #23 usar posteriormente.
            pilhaNomesFuncao.push(nome);
            variavelLadoEsquerdo = nome;
            return;
        }
        tipoVariavelEsq      = s.tipo;
        variavelLadoEsquerdo = nome;
    }

    /** #8 - Fim de atribuicao: pop tipo da pilha, verifica compatibilidade. */
    private void acao08_fimAtribuicao(Token token) throws SemanticError {
        if (pilhaTipos.isEmpty()) {
            throw new SemanticError("Atribuicao sem expressao valida",
                    token.getPosition());
        }
        int tipoDir = pilhaTipos.pop();
        int tipoEsq = traduzirTipo(tipoVariavelEsq);
        int r = compilador.tabela.atribType(tipoEsq, tipoDir);
        if (r == compilador.tabela.ERR) {
            throw new SemanticError("Nao e possivel atribuir '" + nomeTipo(tipoDir)
                    + "' a '" + tipoVariavelEsq + "'", token.getPosition());
        }
        if (r == compilador.tabela.WAR) {
            avisos.add("Aviso: possivel perda de dados ao atribuir '"
                    + nomeTipo(tipoDir) + "' a '" + tipoVariavelEsq
                    + "' (posicao " + token.getPosition() + ")");
        }
        Simbolo s = encontrarVariavelAtiva(variavelLadoEsquerdo);
        if (s != null) s.inicializado = true;
        variavelLadoEsquerdo = "";
        tipoVariavelEsq     = "";
    }

    // ===== ESCOPO ========================================================

    /** #9 - Abre escopo (no '{'). */
    private void acao09_abrirEscopo() {
        contadorGeradorEscopo++;
        pilhaEscopo.add(contadorGeradorEscopo);
    }

    /** #10 - Fecha escopo (bloco normal: if/while/for/do/switch). */
    private void acao10_fecharEscopo() {
        if (pilhaEscopo.size() <= 1) return;
        int esc = pilhaEscopo.remove(pilhaEscopo.size() - 1);
        avisarNaoUsadosNoEscopo(esc);
    }

    /** #11 - Fecha escopo de funcao (reseta tipoFuncaoAtual). */
    private void acao11_fecharEscopoFuncao() {
        if (pilhaEscopo.size() <= 1) return;
        int esc = pilhaEscopo.remove(pilhaEscopo.size() - 1);
        avisarNaoUsadosNoEscopo(esc);
        tipoFuncaoAtual    = "";
        contadorParametros = 0;
    }

    // ===== EXPRESSOES ====================================================

    /** #12 - Empilha tipo de operando (literal ou identificador). */
    private void acao12_empilharFator(Token token) throws SemanticError {
        int id = token.getId();
        if (id == t_ID || id == t_KEY_main) {
            Simbolo s = encontrarVariavelAtiva(token.getLexeme());
            if (s == null) {
                throw new SemanticError("'" + token.getLexeme()
                        + "' nao declarado", token.getPosition());
            }
            s.usado = true;
            // se for funcao: empilha nome para #23 (chamada) usar
            if (s.isRotina) {
                pilhaNomesFuncao.push(s.nome);
                return; // nao empilha tipo agora; #23 empilha o tipo de retorno
            }
            if (!s.inicializado && !s.avisadoNaoInicializado) {
                avisos.add("Aviso: '" + s.nome + "' usado sem inicializacao na posicao "
                        + token.getPosition());
                s.avisadoNaoInicializado = true;
            }
            pilhaTipos.push(traduzirTipo(s.tipo));
        } else {
            pilhaTipos.push(traduzirTipo(tipoLiteral(id)));
        }
    }

    /** #13..#20 - Operadores binarios. */
    private void acaoOpBinario(int op, String simbolo, Token token) throws SemanticError {
        if (pilhaTipos.size() < 2) {
            throw new SemanticError("Faltam operandos para '" + simbolo + "'",
                    token.getPosition());
        }
        int dir = pilhaTipos.pop();
        int esq = pilhaTipos.pop();
        int r = compilador.tabela.resultType(esq, dir, op);
        if (r == compilador.tabela.ERR) {
            throw new SemanticError("Tipos incompativeis: " + nomeTipo(esq)
                    + " " + simbolo + " " + nomeTipo(dir), token.getPosition());
        }
        pilhaTipos.push(r);
    }

    // ===== COMANDOS ======================================================

    /** #21 - leia(id): marca id como inicializado e usado. */
    private void acao21_leia(Token token) throws SemanticError {
        Simbolo s = encontrarVariavelAtiva(token.getLexeme());
        if (s == null) {
            throw new SemanticError("'" + token.getLexeme() + "' nao declarado",
                    token.getPosition());
        }
        s.inicializado = true;
        s.usado        = true;
    }

    /** #22 - return: verifica tipo do retorno vs tipo da funcao. */
    private void acao22_return(Token token) throws SemanticError {
        if (tipoFuncaoAtual.isEmpty()) return;
        if ("void".equals(tipoFuncaoAtual)) {
            if (!pilhaTipos.isEmpty()) {
                pilhaTipos.clear();
                throw new SemanticError("Funcao void nao pode retornar valor",
                        token.getPosition());
            }
            return;
        }
        if (pilhaTipos.isEmpty()) {
            throw new SemanticError("Funcao '" + tipoFuncaoAtual
                    + "' deve retornar um valor", token.getPosition());
        }
        int tRet = pilhaTipos.pop();
        int tFun = traduzirTipo(tipoFuncaoAtual);
        int r = compilador.tabela.atribType(tFun, tRet);
        if (r == compilador.tabela.ERR) {
            throw new SemanticError("Tipo de retorno '" + nomeTipo(tRet)
                    + "' incompativel com '" + tipoFuncaoAtual + "'",
                    token.getPosition());
        }
        if (r == compilador.tabela.WAR) {
            avisos.add("Aviso: retorno com possivel perda de dados (posicao "
                    + token.getPosition() + ")");
        }
    }

    /** #23 - Chamada de funcao: valida args e empilha tipo de retorno. */
    private void acao23_chamadaFuncao(Token token) throws SemanticError {
        // Recupera o nome da funcao e a lista de tipos de args
        // (topo da pilha - corresponde a chamada que esta fechando agora).
        if (pilhaNomesFuncao.isEmpty()) {
            throw new SemanticError("Chamada de funcao sem nome no contexto",
                    token.getPosition());
        }
        String nomeFn = pilhaNomesFuncao.pop();
        List<Integer> args = pilhaArgumentos.isEmpty()
                ? new ArrayList<>() : pilhaArgumentos.pop();

        Simbolo fn = null;
        for (Simbolo s : tabelaSimbolos) {
            if (s.nome.equals(nomeFn) && s.isRotina) { fn = s; break; }
        }
        if (fn == null) {
            throw new SemanticError("'" + nomeFn + "' nao e funcao",
                    token.getPosition());
        }
        fn.usado = true;
        // coleta parametros declarados desta funcao
        List<Simbolo> params = new ArrayList<>();
        for (Simbolo s : tabelaSimbolos) {
            if (s.isParametro && perteceAFuncao(s, fn)) params.add(s);
        }
        params.sort((a, b) -> Integer.compare(a.numeroParametro, b.numeroParametro));
        if (params.size() != args.size()) {
            throw new SemanticError("Quantidade de argumentos invalida na chamada de '"
                    + nomeFn + "': esperado " + params.size()
                    + ", recebido " + args.size(), token.getPosition());
        }
        for (int i = 0; i < params.size(); i++) {
            int tp = traduzirTipo(params.get(i).tipo);
            int ta = args.get(i);
            int r  = compilador.tabela.atribType(tp, ta);
            if (r == compilador.tabela.ERR) {
                throw new SemanticError("Tipo incompativel no argumento "
                        + (i + 1) + " da chamada de '" + nomeFn + "'",
                        token.getPosition());
            }
        }
        // empilha tipo de retorno (se a chamada faz parte de uma expressao)
        if (!"void".equals(fn.tipo)) {
            pilhaTipos.push(traduzirTipo(fn.tipo));
        }
    }

    /** #24 - Adiciona um argumento (no topo de pilhaArgumentos). */
    private void acao24_adicionarArgumento() {
        if (pilhaTipos.isEmpty()) return;
        if (pilhaArgumentos.isEmpty()) {
            // seguranca: cria lista se #29 nao tiver disparado por algum motivo
            pilhaArgumentos.push(new ArrayList<>());
        }
        pilhaArgumentos.peek().add(pilhaTipos.pop());
    }

    /** #29 - Abre nova lista de argumentos (push uma nova lista vazia).
     *  Disparada no '(' de cada chamada de funcao. */
    private void acao29_abrirListaArgs() {
        pilhaArgumentos.push(new ArrayList<>());
    }

    /** #25 - Descarta tipo do topo da pilha (escreva, init de vetor). */
    private void acao25_descartarTipo() {
        if (!pilhaTipos.isEmpty()) pilhaTipos.pop();
    }

    // ===== VALIDACAO TIPADA ==============================================

    /** #26 - Valida que o topo da pilha e bool (condicoes). */
    private void acao26_validarBool(Token token) throws SemanticError {
        if (pilhaTipos.isEmpty()) return; // ex: for sem condicao
        int t = pilhaTipos.pop();
        if (t != compilador.tabela.BOO) {
            throw new SemanticError("Condicao deve ser bool, mas e: " + nomeTipo(t),
                    token.getPosition());
        }
    }

    /** #27 - Valida que o topo da pilha e int/char (indices). */
    private void acao27_validarInt(Token token) throws SemanticError {
        if (pilhaTipos.isEmpty()) return;
        int t = pilhaTipos.pop();
        if (t != compilador.tabela.INT && t != compilador.tabela.CHA) {
            throw new SemanticError("Indice de vetor deve ser int ou char, mas e: "
                    + nomeTipo(t), token.getPosition());
        }
    }

    // ===== INC/DEC =======================================================

    /** #28 - ++ ou -- como sentenca (id deve ser numerico). */
    private void acao28_incDec(Token token) throws SemanticError {
        Simbolo s = encontrarVariavelAtiva(variavelLadoEsquerdo);
        if (s == null) return;
        if (!"int".equals(s.tipo) && !"float".equals(s.tipo)
                && !"char".equals(s.tipo)) {
            throw new SemanticError("Operador ++/-- requer tipo numerico, mas '"
                    + s.nome + "' e " + s.tipo, token.getPosition());
        }
        s.usado        = true;
        s.inicializado = true;
        variavelLadoEsquerdo = "";
    }

    // ===== HELPERS =======================================================

    /** Cria simbolo basico e adiciona a tabela (verificando duplicidade). */
    private Simbolo declararSimbolo(Token token) throws SemanticError {
        String nome = token.getLexeme();
        int esc = pilhaEscopo.get(pilhaEscopo.size() - 1);
        for (Simbolo s : tabelaSimbolos) {
            if (s.nome.equals(nome) && s.escopo == esc) {
                throw new SemanticError("'" + nome
                        + "' ja declarado neste escopo", token.getPosition());
            }
        }
        Simbolo s = new Simbolo();
        s.tipo    = this.tipo;
        s.nome    = nome;
        s.escopo  = esc;
        s.posicao = token.getPosition();
        tabelaSimbolos.add(s);
        return s;
    }

    /** Avisos de variaveis nao usadas no escopo que esta fechando. */
    private void avisarNaoUsadosNoEscopo(int esc) {
        for (Simbolo s : tabelaSimbolos) {
            if (s.escopo == esc && !s.isRotina && !s.isParametro && !s.usado) {
                avisos.add("Aviso: '" + s.nome + "' declarado e nao utilizado.");
            }
        }
    }

    /** Heuristica: parametro pertence a uma funcao se foi declarado depois
     *  dela e antes da proxima rotina. */
    private boolean perteceAFuncao(Simbolo param, Simbolo fn) {
        int idxFn = tabelaSimbolos.indexOf(fn);
        int idxP  = tabelaSimbolos.indexOf(param);
        if (idxP <= idxFn) return false;
        for (int i = idxFn + 1; i < idxP; i++) {
            if (tabelaSimbolos.get(i).isRotina) return false;
        }
        return true;
    }

    /** Busca variavel em escopos ativos (do mais interno ao mais externo). */
    private Simbolo encontrarVariavelAtiva(String nome) {
        for (int i = tabelaSimbolos.size() - 1; i >= 0; i--) {
            Simbolo s = tabelaSimbolos.get(i);
            if (s.nome.equals(nome) && pilhaEscopo.contains(s.escopo)) {
                return s;
            }
        }
        return null;
    }

    private int traduzirTipo(String t) {
        if (t == null) return -1;
        switch (t) {
            case "int":    return compilador.tabela.INT;
            case "float":  return compilador.tabela.FLO;
            case "char":   return compilador.tabela.CHA;
            case "String": return compilador.tabela.STR;
            case "bool":   return compilador.tabela.BOO;
            default:       return -1;
        }
    }

    private String nomeTipo(int cod) {
        switch (cod) {
            case compilador.tabela.INT: return "int";
            case compilador.tabela.FLO: return "float";
            case compilador.tabela.CHA: return "char";
            case compilador.tabela.STR: return "String";
            case compilador.tabela.BOO: return "bool";
            default:                    return "desconhecido";
        }
    }

    private String tipoLiteral(int id) {
        if (id == t_LIT_int)         return "int";
        if (id == t_LIT_binario)     return "int";
        if (id == t_LIT_hexadecimal) return "int";
        if (id == t_LIT_float)       return "float";
        if (id == t_LIT_char)        return "char";
        if (id == t_LIT_string)      return "String";
        if (id == t_KEY_true)        return "bool";
        if (id == t_KEY_false)       return "bool";
        return "int";
    }
}