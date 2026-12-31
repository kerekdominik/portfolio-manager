const STORAGE_KEY = 'amountsHidden';

/** Whether amounts are hidden on this device. The browser can refuse to keep anything, then they are shown. */
export function amountsHidden(): boolean {
  try {
    return localStorage.getItem(STORAGE_KEY) === 'true';
  } catch (error) {
    console.warn('The choice to hide amounts could not be read', error);
    return false;
  }
}

/** Without storage the choice holds until the screen is left. */
export function rememberAmountsHidden(hidden: boolean): void {
  try {
    localStorage.setItem(STORAGE_KEY, String(hidden));
  } catch (error) {
    console.warn('The choice to hide amounts could not be remembered', error);
  }
}
