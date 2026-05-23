package compilador;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;

public class IDE extends JFrame {

    JTextArea editorArea;
    JTextArea msgArea;
    JTextArea asmarea;
    JTable symbolTable;
    DefaultTableModel symbolTableModel;

    public IDE() {
        setTitle("IDE - Compilador");
        setSize(1000, 650);
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        editorArea = new JTextArea();
        editorArea.setFont(new Font("Monospaced", Font.PLAIN, 14));
        JScrollPane editorScroll = new JScrollPane(editorArea);

        msgArea = new JTextArea();
        msgArea.setFont(new Font("Monospaced", Font.PLAIN, 14));
        msgArea.setEditable(false);
        JScrollPane msgScroll = new JScrollPane(msgArea);

        asmarea = new JTextArea();
        asmarea.setFont(new Font("Monospaced", Font.PLAIN, 14));
        asmarea.setEditable(false);
        JScrollPane asmScroll = new JScrollPane(asmarea);


        symbolTableModel = new DefaultTableModel(
                new Object[]{"Nome", "Tipo", "Modalidade", "Escopo", "Posicao", "Usado", "Inicializado"},
                0
        );
        symbolTable = new JTable(symbolTableModel);
        JScrollPane tableScroll = new JScrollPane(symbolTable);

        JTabbedPane bottomTabs = new JTabbedPane();
        bottomTabs.addTab("Mensagens", msgScroll);
        bottomTabs.addTab("Tabela de simbolos", tableScroll);
        bottomTabs.addTab("Código ASM", asmScroll);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, editorScroll, bottomTabs);
        split.setDividerLocation(420);

        JButton btnCompilar = new JButton("Compilar (F5)");
        btnCompilar.addActionListener(e -> compilar());

        getRootPane().registerKeyboardAction(
                e -> compilar(),
                KeyStroke.getKeyStroke("F5"),
                JComponent.WHEN_IN_FOCUSED_WINDOW
        );

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        toolbar.add(btnCompilar);

        add(toolbar, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);

        setVisible(true);
    }

    void compilar() {
        msgArea.setText("");
        asmarea.setText("");
        limparTabela();
        String codigo = editorArea.getText();

        try {
            Lexico lexico = new Lexico(codigo);
            Sintatico sintatico = new Sintatico();
            Semantico semantico = new Semantico();

            semantico.iniciar();
            sintatico.parse(lexico, semantico);
            semantico.finalizar();
            atualizarTabela(semantico);
            asmarea.setText(semantico.gerarAssembly());
            StringBuilder mensagem = new StringBuilder();
            mensagem.append("Programa aceito! Analise sintatica e semantica concluidas.");


            for (String aviso : semantico.getWarnings()) {
                mensagem.append("\n").append(aviso);
            }
            msgArea.setText(mensagem.toString());
        } catch (LexicalError e) {
            msgArea.setText("Erro Lexico (posicao " + e.getPosition() + "): " + e.getMessage());
        } catch (SyntacticError e) {
            msgArea.setText("Erro Sintatico (posicao " + e.getPosition() + "): " + e.getMessage());
        } catch (SemanticError e) {
            msgArea.setText("Erro Semantico (posicao " + e.getPosition() + "): " + e.getMessage());
        }

    }

    void atualizarTabela(Semantico semantico) {
        Object[][] dados = semantico.getSymbolTableData();
        for (Object[] linha : dados) {
            symbolTableModel.addRow(linha);
        }
    }

    void limparTabela() {
        symbolTableModel.setRowCount(0);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(IDE::new);
    }
}
