/** Booking statuses in the farmer's words. */
export const BOOKING_STATUS = {
  BOOKED: { label: 'Booked', tone: '' },
  CONFIRMED: { label: 'Confirmed', tone: '' },
  ON_THE_WAY: { label: 'With you', tone: 'warn' },
  OUT: { label: 'With you', tone: 'warn' },
  DONE: { label: 'Returned', tone: 'good' },
  CANCELLED: { label: 'Cancelled', tone: 'muted' },
};

export const CATEGORY = {
  BREAKDOWN: 'Machine broke down',
  OPERATOR_ABSENT: 'Operator did not come',
  WRONG_BILL: 'Wrong bill',
  OTHER: 'Something else',
};
