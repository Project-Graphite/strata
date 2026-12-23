-- Countries whose banks each person has turned off for reading their messages. Nobody has any off until they say so
ALTER TABLE "users" ADD COLUMN     "muted_bank_regions" TEXT[] DEFAULT ARRAY[]::TEXT[];
