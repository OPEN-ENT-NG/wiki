import { Button, Flex, Grid, useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import { Controller, useFormContext } from 'react-hook-form';
import SimpleRadioCard from '~/components/SimpleRadioCard/SimpleRadioCard';
import { IconQuestion } from '@edifice.io/react/icons';
import AIFormFieldLayout from '../AIFormFieldLayout/AIFormFieldLayout';
import './AIFormSubject.css';
import { ChangeEvent } from 'react';

export interface AIFormSubjectValues {
  subject: string;
}

export interface AIFormSubjectProps {
  subjects?: string[];
  specificSubjects?: string[];
  positionNumber?: number;
  onChange: (event: ChangeEvent<HTMLInputElement>) => void;
}

const AIFormSubject = ({
  subjects,
  specificSubjects,
  positionNumber,
  onChange: handleSubjectChange,
}: AIFormSubjectProps) => {
  const { control } = useFormContext<AIFormSubjectValues>();
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  const handleSubjectSuggestionClick = () => {
    window.open(
      'https://survey.edifice.io/index.php/679298?newtest=Y&lang=fr',
      '_blank',
    );
  };

  if (!subjects && !specificSubjects) return;

  return (
    <AIFormFieldLayout
      title={t('wiki.assistant.ai.step1.subject', { ns: appCode })}
      positionNumber={positionNumber}
    >
      {subjects && subjects.length > 0 && (
        <div className="ai-form-subjects">
          <h5 className="ai-form-subjects__title">
            {t('wiki.assistant.ai.step1.subject.title', 'Enseignements')}
          </h5>
          <Controller
            name="subject"
            control={control}
            rules={{ required: true }}
            render={({ field: { value, onChange } }) => (
              <Grid className="ai-form-subjects__grid gap-12">
                {subjects &&
                  subjects.map((subject) => (
                    <Grid.Col key={subject} sm="2" md="4">
                      <SimpleRadioCard
                        data-testid="ai-form-subject-radio"
                        label={subject}
                        value={subject}
                        // TODO image={}
                        groupName="subject"
                        selectedValue={value}
                        onChange={(v) => {
                          onChange(v);
                          handleSubjectChange(v);
                        }}
                      />
                    </Grid.Col>
                  ))}
              </Grid>
            )}
          />
        </div>
      )}

      {specificSubjects && specificSubjects.length > 0 && (
        <div className="ai-form-subjects-specifics">
          <h5 className="ai-form-subjects-specifics__title">
            {t(
              'wiki.assistant.ai.step1.subject.specifics.title',
              'Enseignements spécifiques',
            )}
          </h5>
          <Grid className="ai-form-subjects-specifics__grid gap-12">
            {specificSubjects?.map((specificSubject) => (
              <Grid.Col key={specificSubject} sm="2" md="4">
                <Controller
                  name="subject"
                  control={control}
                  rules={{ required: true }}
                  render={({ field: { value, onChange } }) => (
                    <SimpleRadioCard
                      data-testid="ai-form-subject-specific-radio"
                      label={specificSubject}
                      value={specificSubject}
                      // TODO image={}
                      groupName="subject"
                      selectedValue={value}
                      onChange={(v) => {
                        onChange(v);
                        handleSubjectChange(v);
                      }}
                    />
                  )}
                />
              </Grid.Col>
            ))}
          </Grid>
        </div>
      )}

      {/* Subject suggestion "card" button */}
      <Flex>
        <Button
          data-testid="ai-form-subject-suggestion-button"
          variant="outline"
          color="tertiary"
          leftIcon={<IconQuestion />}
          onClick={handleSubjectSuggestionClick}
          className="border-gray-400 mt-12"
          style={{ height: '65px' }}
        >
          {t('wiki.assistant.ai.step1.subject.suggestion', {
            ns: appCode,
          })}
        </Button>
      </Flex>
    </AIFormFieldLayout>
  );
};

export default AIFormSubject;
