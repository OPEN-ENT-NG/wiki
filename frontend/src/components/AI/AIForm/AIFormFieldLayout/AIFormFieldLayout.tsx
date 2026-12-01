import { Flex } from '@edifice.io/react';
import './AIFormFieldLayout.css';
import NumberLabel from '~/components/NumberLabel/NumberLabel';

export interface AIFormFieldLayoutProps {
  title: string;
  number?: number;
  description?: string;
  withBorder?: boolean;
  children: React.ReactNode;
}

const AIFormFieldLayout = ({
  title,
  number,
  description,
  withBorder = false,
  children,
}: AIFormFieldLayoutProps) => {
  const extraClasses = withBorder && 'ai-form-field-border';

  return (
    <div className={`ai-form-field ${extraClasses}`}>
      <Flex align="center">
        {number && (
          <NumberLabel number={number} className="ai-form-field__number" />
        )}
        <h3 className="ai-form-field__title">{title}</h3>
      </Flex>
      {description && (
        <div className="ai-form-field__description">{description}</div>
      )}
      <div className="ai-form-field__input">{children}</div>
    </div>
  );
};

export default AIFormFieldLayout;
