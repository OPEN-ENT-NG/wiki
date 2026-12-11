import { useQuery } from '@tanstack/react-query';
import { SchoolTypeValue } from '~/components/AI/AIForm/AIFormSchoolType/AIFormSchoolType';
import { AIService } from '~/services/api/assistant/assistant.service';
import {
  ReferentielDto,
  ReferentielSubject,
} from '~/services/api/assistant/assistant.types';

export interface FormValues {
  schoolType: SchoolTypeValue;
  level: string;
  jobFamily: string;
  subject: string;
}

export const useReferentiel = (formValues: FormValues) => {
  // Referentiel fetched once from the backend (it only changes on redeploy)
  const { data: referentiel }: { data: ReferentielDto | undefined } = useQuery({
    queryKey: ['assistant', 'referentiel'],
    queryFn: AIService.getReferentiel,
    staleTime: Infinity,
  });

  // School type values (ex: "college", "lycee_pro", ...)
  const schoolTypeValues: SchoolTypeValue[] = Object.keys(
    referentiel ?? {},
  ) as SchoolTypeValue[];

  // Data corresponding to the Selected School Type
  const selectedSchoolData = formValues.schoolType
    ? referentiel?.[formValues.schoolType]
    : undefined;

  // Selected level
  const selectedLevel = selectedSchoolData?.find(
    (schoolData) => schoolData.level === formValues.level,
  );

  // Level values (ex: "6ème", "5ème", "4ème", ...)
  let levelValues: string[] = [];
  if (formValues.schoolType) {
    levelValues =
      selectedSchoolData?.map((schoolData) => {
        return schoolData.level;
      }) ?? [];
  }

  // JobFamily values ("Tronc commun", "Métiers de la construction durable, du bâtiment et des travaux publics", ...)
  const hasJobFamilyData = selectedLevel && 'families' in selectedLevel;
  const hasNoJobFamilyData = selectedLevel && 'subjects' in selectedLevel;

  const jobFamilies: string[] | undefined =
    (hasJobFamilyData &&
      selectedLevel.families?.map((family) => family.label)) ||
    undefined;

  const selectedJobFamily = hasJobFamilyData
    ? selectedLevel.families?.find(
        (family) => family.label === formValues.jobFamily,
      )
    : undefined;

  // Subject values (Enseignements : "Maths", "Français", "SVT", ...)
  const subjectValues: string[] | undefined =
    (formValues.schoolType && formValues.level && hasNoJobFamilyData
      ? selectedLevel.subjects?.map((subject) => subject.label)
      : selectedJobFamily?.subjects.map((subject) => subject.label)) ||
    undefined;

  // Specific subject values (Enseignements spécifiques : "Conseil vente", "Activités pluridisciplinaires", ...)
  const specificSubjectValues: string[] | undefined =
    (formValues.schoolType && formValues.level && hasNoJobFamilyData
      ? selectedLevel.specific_subjects?.map((subject) => subject.label)
      : selectedJobFamily?.specific_subjects.map((subject) => subject.label)) ||
    undefined;

  // Sequence values (ex: "Les nombres entiers et décimaux", "Les fractions", ...)
  let selectedSubject: ReferentielSubject | undefined = undefined;
  if (hasJobFamilyData && selectedJobFamily) {
    selectedSubject =
      (selectedJobFamily &&
        selectedJobFamily.subjects.find(
          (subject) => subject.label === formValues.subject,
        )) ||
      selectedJobFamily.specific_subjects.find(
        (subject) => subject.label === formValues.subject,
      );
  } else if (hasNoJobFamilyData) {
    selectedSubject =
      selectedLevel?.subjects?.find(
        (subject) => subject.label === formValues.subject,
      ) ||
      selectedLevel?.specific_subjects?.find(
        (subject) => subject.label === formValues.subject,
      );
  }

  const sequenceValues = selectedSubject?.sequences;

  return {
    schoolTypeValues,
    levelValues,
    jobFamilies,
    subjectValues,
    specificSubjectValues,
    sequenceValues,
  };
};
