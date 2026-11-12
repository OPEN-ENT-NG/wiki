import './NumberLabel.css';

export interface NumberLabelProps {
  number: number;
  className: string;
}

const NumberLabel = ({ number, className }: NumberLabelProps) => {
  const clazzName = `number-label ${className}`;
  return <div className={clazzName}>{number}</div>;
};

export default NumberLabel;
