export const REGISTRATION_STATUS_VALUES = [
  'INCOMPLETE', 'CANDIDATE', 'RECORDED', 'QUALIFIED', 'STANDARD',
  'PREFERRED_STANDARD', 'SUPERSEDED', 'RETIRED', 'HISTORICAL', 'APPLICATION',
] as const;

export interface EnumFilterOption {
  text: string;
  value: string;
}

export function buildRegistrationStatusFilters(t: (key: string) => string): EnumFilterOption[] {
  return REGISTRATION_STATUS_VALUES.map((code) => ({
    text: t(`registrationStatus.${code}`),
    value: code,
  }));
}
