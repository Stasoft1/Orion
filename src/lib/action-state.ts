export type ActionState = {
  status: "idle" | "error" | "success";
  error?: string;
  secret?: string;
};

export const initialState: ActionState = { status: "idle" };
