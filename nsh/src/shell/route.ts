import { signal } from "nsh";

export type Route = "overview" | "details" | "live" | "settings" | "about";

/**
 * The current page. It lives outside the shell so a page can tell whether it
 * is on screen — the live sampler stops when it is not.
 */
export const route = signal<Route>("overview");
