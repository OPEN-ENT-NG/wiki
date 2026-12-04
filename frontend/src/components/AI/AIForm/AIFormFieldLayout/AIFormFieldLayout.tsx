import { Flex } from '@edifice.io/react';
import './AIFormFieldLayout.css';
import NumberLabel from '~/components/NumberLabel/NumberLabel';

export interface AIFormFieldLayoutProps {
  title: string;
  // the Number to shwo on the left of the Field Title (ex: 1. Sequence)
  positionNumber?: number;
  description?: string;
  withBorder?: boolean;
  children: React.ReactNode;
}

const AIFormFieldLayout = ({
  title,
  positionNumber,
  description,
  withBorder = false,
  children,
}: AIFormFieldLayoutProps) => {
  const extraClasses = withBorder && 'ai-form-field-border';

  return (
    <div className={`ai-form-field ${extraClasses}`}>
      <Flex align="center">
        {positionNumber && (
          <NumberLabel
            number={positionNumber}
            className="ai-form-field__number"
          />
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
