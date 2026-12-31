import { ParamMap } from '@angular/router';

/** The view of joint accounts in the address. The personal one is left out of it. */
export const JOINT_VIEW = 'joint';

export function isJointView(address: ParamMap): boolean {
  return address.get('view') === JOINT_VIEW;
}

/** For a router link or a navigation. */
export function viewParam(joint: boolean): string | null {
  return joint ? JOINT_VIEW : null;
}
