import * as React from "react";
import { cn } from "./cn";

export const Input = React.forwardRef<
  HTMLInputElement,
  React.InputHTMLAttributes<HTMLInputElement>
>(({ className, ...props }, ref) => (
  <input
    ref={ref}
    className={cn(
      "flex min-h-11 w-full rounded-md border border-[var(--dharti-divider)] bg-[var(--dharti-surface)] px-3 py-2 text-base text-[var(--dharti-text)] placeholder:text-[var(--dharti-text-muted)] focus-visible:border-[var(--dharti-accent)] disabled:cursor-not-allowed disabled:opacity-50 md:min-h-10 md:text-sm",
      className,
    )}
    {...props}
  />
));
Input.displayName = "Input";

export function Label({
  className,
  ...props
}: React.LabelHTMLAttributes<HTMLLabelElement>) {
  return (
    <label
      className={cn("block text-sm font-medium text-[var(--dharti-text)]", className)}
      {...props}
    />
  );
}
