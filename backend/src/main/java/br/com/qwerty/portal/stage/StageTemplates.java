package br.com.qwerty.portal.stage;

import java.util.List;

import br.com.qwerty.portal.project.ServiceType;

/** Etapas padrao por tipo de servico (seed em codigo, como previsto no MVP). */
public final class StageTemplates {

    private StageTemplates() {
    }

    public static List<String> forService(ServiceType type) {
        return switch (type) {
            case VIDEO -> List.of("Roteiro", "Pré-produção", "Captação", "Edição", "Color e áudio", "Entrega");
            case WEBSITE, APP -> List.of("Briefing", "Wireframe", "Layout", "Desenvolvimento", "Testes",
                    "Publicação");
            case MARKETING -> List.of("Planejamento", "Criação das peças", "Aprovação", "Veiculação", "Relatório");
            case AI_CHATBOT -> List.of("Descoberta", "Base de conhecimento", "Configuração do assistente",
                    "Testes com usuários", "Implantação");
            case OTHER -> List.of("Briefing", "Execução", "Entrega");
        };
    }
}
