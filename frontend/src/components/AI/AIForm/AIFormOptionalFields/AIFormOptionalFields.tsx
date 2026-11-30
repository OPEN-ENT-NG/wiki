import { Alert, useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import AIFormPriorKnowledge, {
  AIFormPriorKnowledgeValues,
} from './AIFormPreviousKnowledge/AIFormPriorKnowledge';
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

export type OptionalFieldsFormValues = AIFormPriorKnowledgeValues &
  AIFormAccrocheValues &
  AIFormDifficultiesValues &
  AIFormInclusionValues;

const AIFormOptionalFields = () => {
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <div className="ai-form-optional">
      {/* Information message */}
      <Alert type="info" className="ai-form-optional__alert">
        {t(
          'wiki.assistant.ai.form.optional.alert.info',
          "Les champs ci-dessous sont facultatifs. Vous connaissez vos élèves mieux que personne. Si vous le souhaitez, quelques précisions permettront d'ajuster la séquence à vos élèves.",
        )}
      </Alert>

      {/* Optional fields */}
      <AIFormPriorKnowledge />
      <AIFormAccroche />
      <AIFormDifficulties />
      <AIFormInclusion />
    </div>
  );
};

export default AIFormOptionalFields;
