import { z } from "zod";

export const phoneSchema = z.string().trim().regex(/^[6-9]\d{9}$/);
export const pinSchema = z.string().trim().regex(/^\d{4,6}$/);
export const otpSchema = z.string().trim().regex(/^\d{6}$/);

export const staffLoginSchema = z.object({
  email: z.string().trim().email().toLowerCase(),
  password: z.string().min(1).max(72),
});

export const operatorLoginSchema = z.object({
  phone: phoneSchema,
  pin: pinSchema,
});

export const farmerRequestOtpSchema = z.object({
  phone: phoneSchema,
  farmerId: z.string().trim().min(1).optional(),
});

export const farmerLoginSchema = z.object({
  phone: phoneSchema,
  otp: otpSchema,
  farmerId: z.string().trim().min(1).optional(),
});
