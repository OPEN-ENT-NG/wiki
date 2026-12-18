import {
  Button,
  Dropdown,
  Flex,
  FormControl,
  Grid,
  Label,
  RadioCard,
  TextArea,
  useEdificeClient,
} from '@edifice.io/react';
import { IconPlus } from '@edifice.io/react/icons';
import { Controller, useFormContext } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import {
  AI_FORM_SEANCES_DURATION,
  MAX_AI_SEQUENCE_THEME_LENGTH,
} from '~/config';
import { NumberStepper } from '~/components/NumberStepper/NumberStepper';
import './AIFormSequenceField.css';
import AIFormFieldLayout from '../AIFormFieldLayout/AIFormFieldLayout';
import { useDuration } from '~/hooks';

export type AIFormSequenceType = 'program' | 'theme';

export interface AIFormSequenceFieldValues {
  sequenceType: AIFormSequenceType;
  sequenceContentProgram: string;
  sequenceContentTheme: string;
  seancesCount: number;
  seancesDuration: number;
}

export interface AIFormSequenceFieldProps {
  data: string[];
  sequenceType: AIFormSequenceType;
  withSeances?: boolean;
  positionNumber?: number;
  onChangeSequenceType?: (sequenceType: AIFormSequenceType) => void;
  onChangeSequenceProgram?: (sequenceProgram: string) => void;
  onChangeSequenceTheme?: (sequenceTheme: string) => void;
  onChangeSeanceCount?: (seanceCount: number) => void;
  onChangeSeanceDuration?: (seanceDuration: number) => void;
}

const AIFormSequenceField = ({
  data,
  sequenceType,
  withSeances = true,
  positionNumber: number,
  onChangeSequenceType,
  onChangeSequenceProgram,
  onChangeSequenceTheme,
  onChangeSeanceCount,
  onChangeSeanceDuration,
}: AIFormSequenceFieldProps) => {
  const { control } = useFormContext<AIFormSequenceFieldValues>();
  const { formatMinutes } = useDuration();

  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <AIFormFieldLayout
      title={t('wiki.assistant.ai.form.sequence.title', 'Séquence')}
      positionNumber={number}
      withBorder={true}
    >
      {/*
       * Choose Sequence Type Radio Cards:
       * - Dropdown "program"
       * - TextArea "theme"
       */}
      <Grid className="ai-form-sequenceType__radios">
        <Grid.Col sm="4" xl="6">
          {/* Program Radio Card */}
          <Controller
            name="sequenceType"
            control={control}
            rules={{ required: true }}
            render={({ field: { value, onChange } }) => (
              <RadioCard
                data-testid="ai-form-sequence-program-radio"
                label={t(
                  'wiki.assistant.ai.form.sequence.program.choose.label',
                  'Choisir dans le programme',
                )}
                value="program"
                description={t(
                  'wiki.assistant.ai.form.sequence.program.choose.description',
                  'À partir du programme officiel et des référentiels',
                )}
                groupName="sequenceType"
                selectedValue={value}
                onChange={(v) => {
                  onChange(v);
                  onChangeSequenceType?.(v.target.value as AIFormSequenceType);
                }}
              />
            )}
          />
        </Grid.Col>

        <Grid.Col sm="4" xl="6">
          {/* Theme Radio Card */}
          <Controller
            name="sequenceType"
            control={control}
            rules={{ required: true }}
            render={({ field: { value, onChange } }) => (
              <RadioCard
                data-testid="ai-form-sequence-theme-radio"
                label={t(
                  'wiki.assistant.ai.form.sequence.theme.choose.label',
                  'Renseigner manuellement la séquence',
                )}
                value="theme"
                description={t(
                  'wiki.assistant.ai.form.sequence.theme.choose.description',
                  'Pour une séquence absente ou supplémentaire',
                )}
                groupName="sequenceType"
                selectedValue={value}
                onChange={(v) => {
                  onChange(v);
                  onChangeSequenceType?.(v.target.value as AIFormSequenceType);
                }}
              />
            )}
          />
        </Grid.Col>
      </Grid>

      {/* Sequence Program Dropdown */}
      {sequenceType === 'program' && (
        <FormControl id="ai-form-sequence-program" isRequired>
          <Label>
            {t('wiki.assistant.ai.form.sequence.program.label', 'Séquence')}
          </Label>
          <Controller
            name="sequenceContentProgram"
            control={control}
            rules={{ required: true }}
            render={({ field: { value, onChange } }) => (
              <Dropdown block data-testid="ai-form-sequence-program-dropdown">
                <Dropdown.Trigger
                  size="md"
                  label={
                    value ? (
                      <span className="text-truncate" title={value}>
                        {value}
                      </span>
                    ) : (
                      t(
                        'wiki.assistant.ai.form.sequence.program.select',
                        '-- Choisir une séquence --',
                      )
                    )
                  }
                />
                <Dropdown.Menu
                  role="listbox"
                  className="ai-form-sequence-program__menu"
                >
                  {data.map((sequence) => (
                    <Dropdown.Item
                      key={sequence}
                      type="action"
                      onClick={() => {
                        onChange(sequence);
                        onChangeSequenceProgram?.(sequence);
                      }}
                    >
                      <span className="text-truncate" title={sequence}>
                        {sequence}
                      </span>
                    </Dropdown.Item>
                  ))}
                  <Flex justify="center" className="mt-8">
                    <Button
                      data-testid="ai-form-sequence-suggest-button"
                      type="button"
                      color="secondary"
                      variant="outline"
                      style={{ width: '100%' }}
                      leftIcon={<IconPlus />}
                      onClick={() => {}}
                    >
                      {t(
                        'wiki.assistant.ai.form.sequence.program.button.add.sequence',
                        'Suggérer une séquence',
                      )}
                    </Button>
                  </Flex>
                </Dropdown.Menu>
              </Dropdown>
            )}
          />
        </FormControl>
      )}

      {/* Sequence Theme Textarea */}
      {sequenceType === 'theme' && (
        <FormControl id="ai-form-sequence-theme" isRequired>
          <Label>
            {t('wiki.assistant.ai.form.sequence.theme.label', 'Séquence')}
          </Label>
          <Controller
            name="sequenceContentTheme"
            control={control}
            rules={{ required: true, maxLength: MAX_AI_SEQUENCE_THEME_LENGTH }}
            render={({ field: { value, onChange } }) => (
              <FormControl id="ai-form-sequence-theme" isRequired>
                <TextArea
                  data-testid="ai-form-sequence-theme-textarea"
                  placeholder={t(
                    'wiki.assistant.ai.form.sequence.theme.placeholder',
                    'Ex: La division cellulaire de la mitose et de la méiose',
                  )}
                  size="md"
                  maxLength={MAX_AI_SEQUENCE_THEME_LENGTH}
                  showCounter
                  value={value}
                  onChange={(v) => {
                    onChange(v);
                    onChangeSequenceTheme?.(v.target.value);
                  }}
                />
              </FormControl>
            )}
          />
        </FormControl>
      )}

      {/* Seances number and duration */}
      {withSeances && (
        <Grid className="ai-form-sequence-seances">
          <Grid.Col sm="4" xl="6">
            {/* Seances number */}
            <FormControl id="ai-form-sequence-seancesCount" isRequired>
              <Label>
                {t(
                  'wiki.assistant.ai.form.sequence.seances.nb.label',
                  'Nombre de séances',
                )}
              </Label>
              <Controller
                name="seancesCount"
                control={control}
                rules={{ required: true, min: 1, max: 6 }}
                render={({ field: { value, onChange } }) => (
                  <NumberStepper
                    id="ai-form-sequence-seances-count"
                    min={1}
                    max={6}
                    decrementLabel={t(
                      'wiki.assistant.ai.form.sequence.seances.decrement',
                      'Diminuer',
                    )}
                    incrementLabel={t(
                      'wiki.assistant.ai.form.sequence.seances.increment',
                      'Augmenter',
                    )}
                    formatValue={(count) =>
                      count === 1
                        ? `${count} ${t('wiki.assistant.ai.form.sequence.seance', 'séance')}`
                        : `${count} ${t('wiki.assistant.ai.form.sequence.seances', 'séances')}`
                    }
                    value={value}
                    onChange={(v) => {
                      onChange(v);
                      onChangeSeanceCount?.(v);
                    }}
                  />
                )}
              />
            </FormControl>
          </Grid.Col>

          <Grid.Col sm="4" xl="6">
            {/* Seances duration */}
            <FormControl id="ai-form-sequence-seancesCount" isRequired>
              <Label>
                {t(
                  'wiki.assistant.ai.form.sequence.seances.duration.label',
                  'Durée des séances',
                )}
              </Label>
              <Controller
                name="seancesDuration"
                control={control}
                rules={{ required: true, min: 45, max: 120 }}
                render={({ field: { value, onChange } }) => (
                  <NumberStepper
                    id="ai-form-sequence-seances-duration"
                    possibleValues={AI_FORM_SEANCES_DURATION}
                    decrementLabel={t(
                      'wiki.assistant.ai.form.sequence.seances.decrement',
                      'Diminuer',
                    )}
                    incrementLabel={t(
                      'wiki.assistant.ai.form.sequence.seances.increment',
                      'Augmenter',
                    )}
                    formatValue={formatMinutes}
                    value={value}
                    onChange={(v) => {
                      onChange(v);
                      onChangeSeanceDuration?.(v);
                    }}
                  />
                )}
              />
            </FormControl>
          </Grid.Col>
        </Grid>
      )}
    </AIFormFieldLayout>
  );
};

export default AIFormSequenceField;
