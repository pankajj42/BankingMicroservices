import { AppBar, Box, Button, Container, Stack, Toolbar, Typography } from "@mui/material";
import { Link as RouterLink, Outlet } from "react-router-dom";
import { useAuthStore } from "../shared/store/authStore";

const links = [
  { to: "/app/dashboard", label: "Dashboard" },
  { to: "/app/transactions", label: "Transactions" },
  { to: "/app/deposit", label: "Deposit" },
  { to: "/app/withdraw", label: "Withdraw" },
  { to: "/app/transfer/internal", label: "Internal Transfer" },
  { to: "/app/transfer/external", label: "External Transfer" },
];

export function UserPortalLayout() {
  const email = useAuthStore((state) => state.email);
  const logout = useAuthStore((state) => state.logout);

  return (
    <Box>
      <AppBar position="sticky">
        <Toolbar className="flex justify-between gap-4">
          <Stack direction="row" spacing={1} className="items-center">
            <Typography variant="h6">Banking App</Typography>
            <Typography variant="body2" className="opacity-80">{email ?? "Guest"}</Typography>
          </Stack>
          <Stack direction="row" spacing={1} className="flex-wrap justify-end">
            {links.map((link) => (
              <Button key={link.to} color="inherit" component={RouterLink} to={link.to}>
                {link.label}
              </Button>
            ))}
            <Button color="inherit" onClick={logout}>Logout</Button>
          </Stack>
        </Toolbar>
      </AppBar>
      <Container maxWidth="lg" sx={{ py: 4 }}>
        <Outlet />
      </Container>
    </Box>
  );
}

