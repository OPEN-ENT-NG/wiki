import { FormControl, TextArea, useEdificeClient } from '@edifice.io/react';
import { useEffect, useRef } from 'react';
import { MAX_AI_OPTIONAL_FIELDS_LENGTH } from '~/config';
import { useTranslation } from 'react-i18next';
import AIFormFieldLayout from '../../AIFormFieldLayout/AIFormFieldLayout';
import { Controller, useFormContext } from 'react-hook-form';

export interface AIFormPriorKnowledgeValues {
  priorKnowledge: string;
}

export interface AIFormPriorKnowledgeProps {
  positionNumber?: number;
  focusOnMount?: boolean;
  onChangePriorKnowledge?: (priorKnowledge: string) => void;
}

const AIFormPriorKnowledge = ({
  positionNumber,
  focusOnMount = false,
  onChangePriorKnowledge,
}: AIFormPriorKnowledgeProps) => {
  const { control } = useFormContext<AIFormPriorKnowledgeValues>();
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);
  const textareaRef = useRef<HTMLTextAreaElement | null>(null);

  useEffect(() => {
    if (!focusOnMount) return;
    const frame = requestAnimationFrame(() => {
      const textarea = textareaRef.current;
      if (!textarea) return;
      textarea.focus({ preventScroll: true });
      textarea.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    });
    return () => cancelAnimationFrame(frame);
  }, [focusOnMount]);

  return (
    <AIFormFieldLayout
      positionNumber={positionNumber}
      title={t(
        'wiki.assistant.ai.form.priorKnowledge.title',
        'Connaisssances antérieures',
      )}
      description={t(
        'wiki.assistant.ai.form.priorKnowledge.description',
        'Les prérequis indispensables et acquis mobilisables qui vont aider à calibrer la séquence.',
      )}
      withBorder={true}
    >
      <Controller
        name="priorKnowledge"
        control={control}
        rules={{ required: false, maxLength: MAX_AI_OPTIONAL_FIELDS_LENGTH }}
        render={({ field: { value, onChange, ref } }) => (
          <FormControl id="ai-form-priorKnowledge" isOptional>
            <TextArea
              ref={(node) => {
                textareaRef.current = node;
                ref(node);
              }}
              data-testid="ai-form-priorKnowledge-textarea"
              placeholder={t(
                'wiki.assistant.ai.form.priorKnowledge.textarea.placeholder',
                'Ex.: La division cellulaire de la mitose et de la méiose',
              )}
              size="md"
              maxLength={MAX_AI_OPTIONAL_FIELDS_LENGTH}
              showCounter
              value={value}
              onChange={(event) => {
                onChange(event);
                onChangePriorKnowledge?.(event.target.value);
              }}
            />
          </FormControl>
        )}
      />
    </AIFormFieldLayout>
  );
};

export default AIFormPriorKnowledge;
