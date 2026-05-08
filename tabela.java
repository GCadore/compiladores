package compilador;

public class tabela {
    /*
     * Template to help verify type compatibility in a Semantic Analyzer.
     * Available to Computer Science course at UNIVALI.
     * Professor Eduardo Alves da Silva.
     */

    public static final int ERR = -1;
    public static final int OK_ = 0;
    public static final int WAR = 1;

    public static final int INT = 0;
    public static final int FLO = 1;
    public static final int CHA = 2;
    public static final int STR = 3;
    public static final int BOO = 4;

    public static final int SUM = 0;
    public static final int SUB = 1;
    public static final int MUL = 2;
    public static final int DIV = 3;
    public static final int REL = 4; // qualquer operador relacional
    public static final int LOG = 5; // && e ||

    // TIPO DE RETORNO DAS EXPRESSOES ENTRE TIPOS
    // 5 x 5 x 6 = TIPO x TIPO x OPER
    static int expTable[][][] = {
            /* INT */
            {
                    /* INT    */ {INT, INT, INT, FLO, BOO, ERR},
                    /* FLOAT  */ {FLO, FLO, FLO, FLO, BOO, ERR},
                    /* CHAR   */ {INT, INT, INT, FLO, BOO, ERR},
                    /* STRING */ {STR, ERR, ERR, ERR, ERR, ERR},
                    /* BOOL   */ {ERR, ERR, ERR, ERR, ERR, ERR}
            },
            /* FLOAT */
            {
                    /* INT    */ {FLO, FLO, FLO, FLO, BOO, ERR},
                    /* FLOAT  */ {FLO, FLO, FLO, FLO, BOO, ERR},
                    /* CHAR   */ {FLO, FLO, FLO, FLO, BOO, ERR},
                    /* STRING */ {STR, ERR, ERR, ERR, ERR, ERR},
                    /* BOOL   */ {ERR, ERR, ERR, ERR, ERR, ERR}
            },
            /* CHAR */
            {
                    /* INT    */ {INT, INT, INT, FLO, BOO, ERR},
                    /* FLOAT  */ {FLO, FLO, FLO, FLO, BOO, ERR},
                    /* CHAR   */ {INT, INT, INT, FLO, BOO, ERR},
                    /* STRING */ {STR, ERR, ERR, ERR, ERR, ERR},
                    /* BOOL   */ {ERR, ERR, ERR, ERR, ERR, ERR}
            },
            /* STRING */
            {
                    /* INT    */ {STR, ERR, ERR, ERR, ERR, ERR},
                    /* FLOAT  */ {STR, ERR, ERR, ERR, ERR, ERR},
                    /* CHAR   */ {STR, ERR, ERR, ERR, ERR, ERR},
                    /* STRING */ {STR, ERR, ERR, ERR, BOO, ERR},
                    /* BOOL   */ {STR, ERR, ERR, ERR, ERR, ERR}
            },
            /* BOOL */
            {
                    /* INT    */ {ERR, ERR, ERR, ERR, ERR, ERR},
                    /* FLOAT  */ {ERR, ERR, ERR, ERR, ERR, ERR},
                    /* CHAR   */ {ERR, ERR, ERR, ERR, ERR, ERR},
                    /* STRING */ {STR, ERR, ERR, ERR, ERR, ERR},
                    /* BOOL   */ {ERR, ERR, ERR, ERR, BOO, BOO}
            }
    };

    // ATRIBUICOES COMPATIVEIS
    // linha = tipo de destino, coluna = tipo de origem
    static int atribTable[][] = {
            /*          INT  FLO  CHA  STR  BOO */
            /* INT */ {OK_, WAR, OK_, ERR, ERR},
            /* FLO */ {OK_, OK_, OK_, ERR, ERR},
            /* CHA */ {WAR, WAR, OK_, ERR, ERR},
            /* STR */ {ERR, ERR, ERR, OK_, ERR},
            /* BOO */ {ERR, ERR, ERR, ERR, OK_}
    };

    static int resultType(int TP1, int TP2, int OP) {
        return expTable[TP1][TP2][OP];
    }

    static int atribType(int TP1, int TP2) {
        return atribTable[TP1][TP2];
    }
}
