import {
  Alert,
  Badge,
  Flex,
  useEdificeClient,
  useToggle,
} from '@edifice.io/react';
import { animated, useTransition } from '@react-spring/web';
import { useTranslation } from 'react-i18next';
import AIFormPriorKnowledge, {
  AIFormPriorKnowledgeValues,
} from './AIFormPriorKnowledge/AIFormPriorKnowledge';
import './AIFormOptionalFields.css';
import AIFormAccroche, {
  AIFormAccrocheValues,
} from './AIFormAccroche/AIFormAccroche';
import AIFormDifficulties, {
  AIFormDifficultiesValues,
} from './AIFormDifficulties/AIFormDifficulties';
import AIFormInclusion, {
  AIFormInclusionValues,
} from './AIFormInclusion/AIFormInclusion';
import {
  IconAdjustSettings,
  IconRafterDown,
  IconRafterUp,
} from '@edifice.io/react/icons';

export type OptionalFieldsFormValues = AIFormPriorKnowledgeValues &
  AIFormAccrocheValues &
  AIFormDifficultiesValues &
  AIFormInclusionValues;

export interface AIFormOptionalFieldsProps {
  onChangePriorKnowledge?: (priorKnowledge: string) => void;
  onChangeAccroche?: (accroche: string) => void;
  onChangeDifficulties?: (difficulties: string) => void;
  onChangeInclusion?: (inclusion: string) => void;
}

const AIFormOptionalFields = ({
  onChangePriorKnowledge,
  onChangeAccroche,
  onChangeDifficulties,
  onChangeInclusion,
}: AIFormOptionalFieldsProps) => {
  const [isExpanded, toggleExpanded] = useToggle(false);

  const optionsTransition = useTransition(isExpanded, {
    from: { opacity: 0 },
    enter: { opacity: 1 },
    leave: { opacity: 0 },
    config: { duration: 200 },
  });

  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <div className="ai-form-optional">
      {/* Dropdown */}
      <Flex
        className={`ai-form-optional__dropdown ${isExpanded ? 'ai-form-optional__dropdown--expanded' : ''}`}
        justify="between"
        align="center"
        onClick={toggleExpanded}
      >
        <Flex
          align="center"
          gap="16"
          className="ai-form-optional__dropdown-content"
        >
          <IconAdjustSettings className="ai-form-optional__dropdown-iconSettings" />
          <Flex
            direction="column"
            gap="4"
            className="ai-form-optional__dropdown-content"
          >
            <h5>
              {t(
                'wiki.assistant.ai.form.optional.advanced',
                'Options avancées',
              )}
            </h5>
            <Flex gap="8" wrap="wrap">
              <Badge
                variant={{
                  type: 'content',
                  level: 'info',
                  background: true,
                }}
              >
                {t(
                  'wiki.assistant.ai.form.priorKnowledge.title',
                  'Connaisssances antérieures',
                )}
              </Badge>
              <Badge
                variant={{
                  type: 'content',
                  level: 'info',
                  background: true,
                }}
              >
                {t(
                  'wiki.assistant.ai.form.accroche.title',
                  'Accroche de la séquence',
                )}
              </Badge>
              <Badge
                variant={{
                  type: 'content',
                  level: 'info',
                  background: true,
                }}
              >
                {t(
                  'wiki.assistant.ai.form.difficulties.title',
                  'Difficultés fréquentes',
                )}
              </Badge>
              <Badge
                variant={{
                  type: 'content',
                  level: 'info',
                  background: true,
                }}
              >
                {t(
                  'wiki.assistant.ai.form.inclusion.title',
                  'Inclusion et différenciation',
                )}
              </Badge>
            </Flex>
          </Flex>
        </Flex>

        {isExpanded ? <IconRafterUp /> : <IconRafterDown />}
      </Flex>

      {/* Options */}
      {optionsTransition(
        (style, item) =>
          item && (
            <animated.div style={style}>
              {/* Information message */}
              <Alert type="info" className="ai-form-optional__alert">
                {t(
                  'wiki.assistant.ai.form.optional.alert.info',
                  "Les champs ci-dessous sont facultatifs. Vous connaissez vos élèves mieux que personne. Si vous le souhaitez, quelques précisions permettront d'ajuster la séquence à vos élèves.",
                )}
              </Alert>

              {/* Optional fields */}
              <AIFormPriorKnowledge
                positionNumber={3}
                focusOnMount
                onChangePriorKnowledge={onChangePriorKnowledge}
              />
              <AIFormAccroche
                positionNumber={4}
                onChangeAccroche={onChangeAccroche}
              />
              <AIFormDifficulties
                positionNumber={5}
                onChangeDifficulties={onChangeDifficulties}
              />
              <AIFormInclusion
                positionNumber={6}
                onChangeInclusion={onChangeInclusion}
              />
            </animated.div>
          ),
      )}
    </div>
  );
};

export default AIFormOptionalFields;
