import * as React from "react";
import { cn } from "./cn";

export type ButtonVariant = "primary" | "secondary" | "outline" | "ghost" | "destructive";
export type ButtonSize = "sm" | "md" | "lg";

export interface ButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant;
  size?: ButtonSize;
}

const variantClasses: Record<ButtonVariant, string> = {
  primary:
    "bg-[var(--dharti-primary)] text-white hover:bg-[var(--dharti-primary-hover)] shadow-xs",
  secondary:
    "bg-[var(--dharti-accent)] text-white hover:bg-[var(--dharti-accent-hover)] shadow-xs",
  outline:
    "border border-[var(--dharti-divider)] bg-[var(--dharti-surface)] text-[var(--dharti-text)] hover:bg-[var(--dharti-surface-muted)]",
  ghost:
    "bg-transparent text-[var(--dharti-text)] hover:bg-[var(--dharti-primary-soft)]",
  destructive:
    "bg-[var(--dharti-status-overdue-fg)] text-white hover:opacity-90",
};

const sizeClasses: Record<ButtonSize, string> = {
  sm: "min-h-9 px-3 text-sm",
  md: "min-h-11 px-4 text-base md:min-h-10 md:text-sm",
  lg: "min-h-12 px-6 text-base",
};

export const Button = React.forwardRef<HTMLButtonElement, ButtonProps>(
  ({ className, variant = "primary", size = "md", type = "button", ...props }, ref) => (
    <button
      ref={ref}
      type={type}
      className={cn(
        "inline-flex items-center justify-center gap-2 rounded-md font-medium transition-colors cursor-pointer disabled:pointer-events-none disabled:opacity-50",
        variantClasses[variant],
        sizeClasses[size],
        className,
      )}
      {...props}
    />
  ),
);
Button.displayName = "Button";
