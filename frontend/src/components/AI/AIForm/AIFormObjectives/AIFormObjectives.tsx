import {
  Button,
  Dropdown,
  Flex,
  FormControl,
  IconButton,
  Input,
  Tooltip,
  useEdificeClient,
} from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import { Controller, useFieldArray, useFormContext } from 'react-hook-form';
import { MAX_AI_OBJECTIVE_LENGTH } from '~/config';
import {
  IconClose,
  IconInfoCircle,
  IconPlus,
  IconQuestion,
} from '@edifice.io/react/icons';
import './AIFormObjectives.css';
import AIFormFieldLayout from '../AIFormFieldLayout/AIFormFieldLayout';

export interface Objective {
  verb: string;
  text: string;
}

export interface ObjectivesFormValues {
  objectives: Objective[];
}

export interface AIFormObjectiveProps {
  data: string[];
  positionNumber?: number;
  onChangeObjectives?: (objectives: Objective[]) => void;
}

const AIFormObjectives = ({
  data,
  positionNumber,
  onChangeObjectives,
}: AIFormObjectiveProps) => {
  const { control, register, getValues } =
    useFormContext<ObjectivesFormValues>();
  const { fields, append, remove } = useFieldArray({
    control,
    name: 'objectives',
  });

  // React Hook Form mutates its internal values in place: send copies to the caller
  const notifyChange = (objectives: Objective[] = getValues('objectives')) =>
    onChangeObjectives?.(objectives.map((objective) => ({ ...objective })));

  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <AIFormFieldLayout
      title={t(
        'wiki.assistant.ai.form.objectives.title',
        "Objectif d'apprentissage",
      )}
      description={t(
        'wiki.assistant.ai.form.objectives.description',
        'Formulez des objectifs d’apprentissage avec un verbe et une description',
      )}
      positionNumber={positionNumber}
      withBorder={true}
    >
      {fields.map((field, index) => {
        const { onChange: onTextChange, ...textField } = register(
          `objectives.${index}.text`,
          {
            required: true,
            maxLength: MAX_AI_OBJECTIVE_LENGTH,
          },
        );

        return (
          // One shared label (legend) for the verb dropdown and the text input
          <fieldset key={field.id} className="ai-form-objectives__fieldset">
            {/* Same markup as the Edifice <Label> of a required FormControl */}
            <legend className="input-label">
              {t('wiki.assistant.ai.form.objectives.label', {
                number: index + 1,
                defaultValue: 'Objectif [[number]]',
              })}
              <em className="input-label__required">*</em>
            </legend>
            <Flex gap="8" direction="fill">
              <FormControl
                id={`objectiveVerb-${field.id}`}
                className="ai-form-objectives__verb"
                isRequired
              >
                <Controller
                  name={`objectives.${index}.verb`}
                  control={control}
                  rules={{ required: true }}
                  render={({ field: { value, onChange } }) => (
                    <Dropdown block data-testid="ai-form-objectives-verb">
                      <Dropdown.Trigger
                        size="md"
                        label={
                          value ||
                          t(
                            'wiki.assistant.ai.form.objectives.dropdown.select',
                            '-- Choisir un objectif --',
                          )
                        }
                      />
                      <Dropdown.Menu role="listbox">
                        {data.map((objective) => (
                          <Dropdown.Item
                            key={objective}
                            type="action"
                            onClick={() => {
                              onChange(objective);
                              notifyChange();
                            }}
                          >
                            {objective}
                          </Dropdown.Item>
                        ))}
                      </Dropdown.Menu>
                    </Dropdown>
                  )}
                />
              </FormControl>

              <FormControl
                id={`objectiveText-${field.id}`}
                className="ai-form-objectives__input"
                isRequired
              >
                <Input
                  maxLength={MAX_AI_OBJECTIVE_LENGTH}
                  placeholder={t(
                    'wiki.assistant.ai.form.objectives.input.placeholder',
                    'Ex: La division cellulaire de la mitose et de la méiose',
                  )}
                  showCounter
                  size="md"
                  type="text"
                  {...textField}
                  onChange={async (event) => {
                    await onTextChange(event);
                    notifyChange();
                  }}
                />
              </FormControl>

              {getValues('objectives')?.length > 1 && (
                <IconButton
                  type="button"
                  icon={<IconClose />}
                  color="tertiary"
                  variant="ghost"
                  onClick={() => {
                    remove(index);
                    notifyChange();
                  }}
                />
              )}
            </Flex>
          </fieldset>
        );
      })}

      {/* Add objective button */}
      {getValues('objectives')?.length < 6 && (
        <Button
          type="button"
          color="primary"
          variant="outline"
          rightIcon={<IconPlus />}
          size="md"
          className="ai-form-objectives__add"
          onClick={() => {
            append({ verb: 'Mémoriser', text: '' });
            notifyChange();
          }}
        >
          {t('wiki.assistant.ai.form.objectives.add', 'Ajouter un objectif')}
        </Button>
      )}

      {/* Bloom Taxonomy */}
      <Flex className="ai-form-objectives__bloom">
        <Tooltip
          icon={<IconInfoCircle />}
          message={t(
            'wiki.assistant.ai.form.objectives.bloom.tooltip.message',
            "La Taxonomie de Bloom est un outil pédagogique qui classe les niveaux de pensée et d'apprentissage du plus simple au plus complexe.",
          )}
          placement="auto"
        >
          <IconButton
            type="button"
            aria-label="Bloom tooltip"
            color="tertiary"
            variant="ghost"
            icon={<IconQuestion />}
          />
        </Tooltip>
        <div>
          <a
            href="https://bloom-1fc2a6.forge.apps.education.fr/"
            target="_blank"
          >
            {t(
              'wiki.assistant.ai.form.objectives.bloom.link',
              'La taxonomie de Bloom',
            )}
          </a>
          &nbsp;:&nbsp;
          <span>
            {t(
              'wiki.assistant.ai.form.objectives.bloom.description',
              'permet de concevoir des activités qui sollicitent différents niveaux cognitifs.',
            )}
          </span>
        </div>
      </Flex>
    </AIFormFieldLayout>
  );
};

export default AIFormObjectives;
