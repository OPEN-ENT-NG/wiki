import { type ReactNode } from 'react';
import {
  FormProvider,
  type DefaultValues,
  type FieldValues,
  type UseFormReturn,
} from 'react-hook-form';
import { Form } from 'react-router-dom';
import { useAIForm } from './useAIForm';

export interface AIFormProps<T extends FieldValues> {
  id: string;
  defaultValues: DefaultValues<T>;
  onSubmit: (formValues: T) => Promise<void>;
  children: ReactNode;
  /** Optional form instance created by the parent, to access form methods (setValue, reset...) outside the form */
  formMethods?: UseFormReturn<T>;
}

const AIForm = <T extends FieldValues>({
  id,
  defaultValues,
  onSubmit,
  children,
  formMethods: externalFormMethods,
}: AIFormProps<T>) => {
  const internalFormMethods = useAIForm<T>({ defaultValues });
  const formMethods = externalFormMethods ?? internalFormMethods;

  return (
    <FormProvider {...formMethods}>
      <Form id={id} role="form" onSubmit={formMethods.handleSubmit(onSubmit)}>
        {children}
      </Form>
    </FormProvider>
  );
};

export default AIForm;
