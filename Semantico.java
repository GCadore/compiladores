package compilador;

import java.util.ArrayList;
import java.util.List;
import java.util.Stack;

public class Semantico implements Constants {

    // simbolos
    public static class Simbolo {
        public String  tipo, nome;
        public int     escopo, posicao;
        public boolean usado, inicializado, avisadoNaoInicializado;
        public boolean isVariavel = true, isVetor, isRotina, isParametro;
        public int     numeroParametro;
        public int tamanho;
    }

    // estados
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
    // pilha de listas de tipos de argumentos
    private final Stack<List<Integer>> pilhaArgumentos = new Stack<>();
    // pilha de nomes de funcao em chamada pra chamada recursiva
    private final Stack<String>       pilhaNomesFuncao = new Stack<>();
    private int contadorGeradorEscopo = 0;

    // geracao de codigo (BIP)
    private final StringBuilder codeSection    = new StringBuilder();
    private final Stack<String> pilhaOperandos = new Stack<>();
    private int contadorTemp = 0;

    // estado para acesso a vetor
    private final Stack<String> pilhaVetoresLeitura = new Stack<>();
    private boolean lhsEhVetor        = false;
    private String  lhsVetorNome      = null;
    private String  lhsVetorIndexTemp = null;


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
        // geracao de codigo
        codeSection.setLength(0);
        pilhaOperandos.clear();
        contadorTemp = 0;
        pilhaVetoresLeitura.clear();
        lhsEhVetor        = false;
        lhsVetorNome      = null;
        lhsVetorIndexTemp = null;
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

    public void executeAction(int action, Token token) throws SemanticError {
        switch (action) {
            case  1: acao01_capturarTipo(token);          break;
            case  2: acao02_declararVariavel(token);      break;
            case  3: acao03_declararFuncao(token);        break;
            case  4: acao04_declararParametro(token);     break;
            case  5: acao05_declararVarFor(token);        break;
            case  6: acao06_marcarVetor(token);                break;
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

    // declaracoes

    //#1
    private void acao01_capturarTipo(Token token) {
        this.tipo = token.getLexeme();
    }

    //#2
    private void acao02_declararVariavel(Token token) throws SemanticError {
        Simbolo s = declararSimbolo(token);
        s.isVariavel = true;
        // guarda para possivel inicializacao na declaracao
        this.tipoVariavelEsq      = s.tipo;
        this.variavelLadoEsquerdo = s.nome;
    }

    //#3
    private void acao03_declararFuncao(Token token) throws SemanticError {
        Simbolo s = declararSimbolo(token);
        s.isVariavel   = false;
        s.isRotina     = true;
        s.inicializado = true;
        s.usado        = true; // funcoes nao geram aviso de "nao usado"
        contadorParametros = 0;
        tipoFuncaoAtual    = s.tipo;
    }

    //#4
    private void acao04_declararParametro(Token token) throws SemanticError {
        Simbolo s = declararSimbolo(token);
        s.isVariavel   = false;
        s.isParametro  = true;
        s.inicializado = true;
        s.usado        = true; // parametros nao geram aviso de "nao usado"
        contadorParametros++;
        s.numeroParametro = contadorParametros;
    }

    //#5
    private void acao05_declararVarFor(Token token) throws SemanticError {
        Simbolo s = declararSimbolo(token);
        s.isVariavel = true;
        this.tipoVariavelEsq      = s.tipo;
        this.variavelLadoEsquerdo = s.nome;
    }

    //#6
    private void acao06_marcarVetor(Token token) {
        if (tabelaSimbolos.isEmpty()) return;
        Simbolo s = tabelaSimbolos.get(tabelaSimbolos.size() - 1);
        s.isVetor      = true;
        s.isVariavel   = false;
        s.inicializado = true;
        s.tamanho      = Integer.parseInt(token.getLexeme());
    }

    // atribuicao

    //#7
    private void acao07_idAlvoAtribuicao(Token token) throws SemanticError {
        String nome = token.getLexeme();
        Simbolo s = encontrarVariavelAtiva(nome);
        if (s == null) {
            throw new SemanticError("'" + nome + "' nao declarado",
                    token.getPosition());
        }
        if (s.isRotina) {
            // chamada de funcao como sentenca: foo(); - empilha o nome
            // para #23 usar depois
            pilhaNomesFuncao.push(nome);
            variavelLadoEsquerdo = nome;
            return;
        }
        tipoVariavelEsq      = s.tipo;
        variavelLadoEsquerdo = nome;
        // GERACAO DE CODIGO: LHS vetor — sinaliza para acao27/acao08 trataem o indice/STOV
        if (s.isVetor) {
            lhsEhVetor        = true;
            lhsVetorNome      = nomeAsm(s);
            lhsVetorIndexTemp = null;
        } else {
            lhsEhVetor        = false;
            lhsVetorNome      = null;
            lhsVetorIndexTemp = null;
        }
    }

    //#8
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

        // GERACAO DE CODIGO: resultado da expressao ja esta no acumulador
        if (lhsEhVetor) {
            // vet[idx] <- exp:  salva exp em temp, posiciona indice em $indr, escreve
            String tmpRhs = novoTemp();
            emit("STO", tmpRhs);
            emit("LD",  lhsVetorIndexTemp);
            emit("STO", "$indr");
            emit("LD",  tmpRhs);
            emit("STOV", lhsVetorNome);
            lhsEhVetor        = false;
            lhsVetorNome      = null;
            lhsVetorIndexTemp = null;
        } else if (s != null && !s.isVetor) {
            emit("STO", nomeAsm(s));
        }

        variavelLadoEsquerdo = "";
        tipoVariavelEsq     = "";
    }

    // escopo

    //#9
    private void acao09_abrirEscopo() {
        contadorGeradorEscopo++;
        pilhaEscopo.add(contadorGeradorEscopo);
    }

    // #10
    private void acao10_fecharEscopo() {
        if (pilhaEscopo.size() <= 1) return;
        int esc = pilhaEscopo.remove(pilhaEscopo.size() - 1);
        avisarNaoUsadosNoEscopo(esc);
    }

    //#11
    private void acao11_fecharEscopoFuncao() {
        if (pilhaEscopo.size() <= 1) return;
        int esc = pilhaEscopo.remove(pilhaEscopo.size() - 1);
        avisarNaoUsadosNoEscopo(esc);
        tipoFuncaoAtual    = "";
        contadorParametros = 0;
    }

    // expressoes

    //#12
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

            // GERACAO DE CODIGO
            if (s.isVetor) {
                // Vetor em expressao: emissao deferida ate acao27 (fim do indice).
                // O save do operando anterior fica a cargo do PRIMEIRO operando do
                // indice (que vera pilhaTipos nao-vazia e emitira STO). Aqui apenas
                // marcamos que ha um vetor pendente; NAO empilhamos tipo, porque o
                // tipo do elemento sera empilhado pela acao27 apos o LDV.
                pilhaVetoresLeitura.push(nomeAsm(s));
                return;
            }
            // Variavel escalar como operando
            if (!pilhaTipos.isEmpty()) {
                String t = novoTemp();
                emit("STO", t);
                pilhaOperandos.push(t);
            }
            emit("LD", nomeAsm(s));

            pilhaTipos.push(traduzirTipo(s.tipo));
        } else {
            // GERACAO DE CODIGO: literal
            if (!pilhaTipos.isEmpty()) {
                String t = novoTemp();
                emit("STO", t);
                pilhaOperandos.push(t);
            }
            emit("LDI", literalParaBip(token));

            pilhaTipos.push(traduzirTipo(tipoLiteral(id)));
        }
    }

    //#13 até o #20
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

        // GERACAO DE CODIGO
        emitirOpBinario(simbolo);
    }

    private void emitirOpBinario(String simbolo) {
        if (pilhaOperandos.isEmpty()) return;  // expressao incompleta — nada a emitir
        String tEsq = pilhaOperandos.pop();    // operando esquerdo salvo em memoria

        switch (simbolo) {
            case "+": {
                // ADD e comutativo: acc = dir + esq = esq + dir
                emit("ADD", tEsq);
                break;
            }
            case "-": {
                // SUB nao e comutativo: precisa garantir acc = esq - dir
                String tDir = novoTemp();
                emit("STO", tDir);   // salva dir (que esta no acc)
                emit("LD",  tEsq);   // restaura esq no acc
                emit("SUB", tDir);   // acc = esq - dir
                break;
            }
            // operadores bit-a-bit (ficam pra quando atacar bitwise no T4)
            case "&": emit("AND", tEsq); break;
            case "|": emit("OR",  tEsq); break;
            // demais operadores (*, /, %, relacionais, logicos) - emissao posterga
            default: break;
        }
    }

    //comandos

    //#21
    private void acao21_leia(Token token) throws SemanticError {
        Simbolo s = encontrarVariavelAtiva(token.getLexeme());
        if (s == null) {
            throw new SemanticError("'" + token.getLexeme() + "' nao declarado",
                    token.getPosition());
        }
        s.inicializado = true;
        s.usado        = true;
    }

    //#22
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

    //#23
    private void acao23_chamadaFuncao(Token token) throws SemanticError {
        // Recupera o nome da funcao e a lista de tipos de args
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
        // coleta parametros declarados da funcao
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
        // empilha tipo de retorno
        if (!"void".equals(fn.tipo)) {
            pilhaTipos.push(traduzirTipo(fn.tipo));
        }
    }

    //#24
    private void acao24_adicionarArgumento() {
        if (pilhaTipos.isEmpty()) return;
        if (pilhaArgumentos.isEmpty()) {
            // seguranca: cria lista se #29 nao tiver disparado por algum motivo
            pilhaArgumentos.push(new ArrayList<>());
        }
        pilhaArgumentos.peek().add(pilhaTipos.pop());
    }

    //#29
    private void acao29_abrirListaArgs() {
        pilhaArgumentos.push(new ArrayList<>());
    }

    // #25
    private void acao25_descartarTipo() {
        if (!pilhaTipos.isEmpty()) pilhaTipos.pop();
    }

    // validacao tipada
    //#26
    private void acao26_validarBool(Token token) throws SemanticError {
        if (pilhaTipos.isEmpty()) return; // ex: for sem condicao
        int t = pilhaTipos.pop();
        if (t != compilador.tabela.BOO) {
            throw new SemanticError("Condicao deve ser bool, mas e: " + nomeTipo(t),
                    token.getPosition());
        }
    }

    // #27
    private void acao27_validarInt(Token token) throws SemanticError {
        if (pilhaTipos.isEmpty()) return;
        int t = pilhaTipos.pop();
        if (t != compilador.tabela.INT && t != compilador.tabela.CHA) {
            throw new SemanticError("Indice de vetor deve ser int ou char, mas e: "
                    + nomeTipo(t), token.getPosition());
        }
        // GERACAO DE CODIGO: o acc contem o valor do indice ja avaliado.
        if (!pilhaVetoresLeitura.isEmpty()) {
            // RHS: vet[idx] como operando -> emite carregamento via indice
            String vet = pilhaVetoresLeitura.pop();
            emit("STO", "$indr");
            emit("LDV", vet);
            // Resultado do vet[idx] vira mais um operando da expressao
            pilhaTipos.push(compilador.tabela.INT);
        } else if (lhsEhVetor && lhsVetorIndexTemp == null) {
            // LHS: salva o indice em temp para a acao08 emitir o STOV depois
            String tmp = novoTemp();
            emit("STO", tmp);
            lhsVetorIndexTemp = tmp;
        }
    }

    //incremental e decremental

    //#28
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

    // helpers

    //Cria simbolo basico e adiciona a tabela (verificando duplicidade).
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

    //Avisos de variaveis nao usadas no escopo que esta fechando
    private void avisarNaoUsadosNoEscopo(int esc) {
        for (Simbolo s : tabelaSimbolos) {
            if (s.escopo == esc && !s.isRotina && !s.isParametro && !s.usado) {
                avisos.add("Aviso: '" + s.nome + "' declarado e nao utilizado.");
            }
        }
    }


    private boolean perteceAFuncao(Simbolo param, Simbolo fn) {
        int idxFn = tabelaSimbolos.indexOf(fn);
        int idxP  = tabelaSimbolos.indexOf(param);
        if (idxP <= idxFn) return false;
        for (int i = idxFn + 1; i < idxP; i++) {
            if (tabelaSimbolos.get(i).isRotina) return false;
        }
        return true;
    }

    // Busca variavel em escopos ativos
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
    
    // GERACAO DE CODIGO (BIP)


    private void emit(String mnem, String operando) {
        codeSection.append("    ").append(mnem).append(" ").append(operando).append("\n");
    }

    private void emit(String instrCompleta) {
        codeSection.append("    ").append(instrCompleta).append("\n");
    }

    private String novoTemp() {
        String nome = "_t" + (++contadorTemp);
        Simbolo s = new Simbolo();
        s.nome         = nome;
        s.tipo         = "int";
        s.escopo       = 0;
        s.isVariavel   = true;
        s.inicializado = true;
        s.usado        = true;
        tabelaSimbolos.add(s);
        return nome;
    }

    private String nomeAsm(Simbolo s) {
        return s.escopo == 0 ? s.nome : s.nome + "_e" + s.escopo;
    }

    private String nomeAsm(String nomeLogico) {
        Simbolo s = encontrarVariavelAtiva(nomeLogico);
        return s == null ? nomeLogico : nomeAsm(s);
    }

    /** Converte um literal pro formato aceito pelo LDI do BIP (sempre inteiro). */
    private String literalParaBip(Token token) {
        int id = token.getId();
        String lex = token.getLexeme();
        if (id == t_LIT_int)         return lex;
        if (id == t_LIT_binario)     return String.valueOf(Integer.parseInt(lex.substring(2), 2));
        if (id == t_LIT_hexadecimal) return String.valueOf(Integer.parseInt(lex.substring(2), 16));
        if (id == t_LIT_char)        return String.valueOf((int) lex.charAt(1));
        if (id == t_KEY_true)        return "1";
        if (id == t_KEY_false)       return "0";
        return lex;
    }

    public String gerarSecaoData() {
        StringBuilder sb = new StringBuilder();
        sb.append(".data\n");
        for (Simbolo s : tabelaSimbolos) {
            if (s.isRotina || s.isParametro) continue;
            if (s.isVetor) {
                int n = Math.max(s.tamanho, 1);
                sb.append(nomeAsm(s)).append(" : ");
                for (int i = 0; i < n; i++) {
                    if (i > 0) sb.append(",");
                    sb.append("0");
                }
                sb.append("\n");
            } else if (s.isVariavel) {
                sb.append(nomeAsm(s)).append(" : 0\n");
            }
        }
        return sb.toString();
    }

    public String gerarAssembly() {
        StringBuilder asm = new StringBuilder();
        asm.append(gerarSecaoData());
        asm.append("\n.text\n");
        asm.append(codeSection);
        asm.append("    HLT\n");
        asm.append(".endtext\n");
        return asm.toString();
    }
}