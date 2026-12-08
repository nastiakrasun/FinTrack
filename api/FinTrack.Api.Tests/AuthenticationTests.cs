using System.IdentityModel.Tokens.Jwt;
using System.Net;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Text.Json;
using System.Text.Json.Serialization;
using FinTrack.Api.Data;
using FinTrack.Api.DTOs;
using FinTrack.Api.Models;
using FinTrack.Api.Services;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.DependencyInjection;

namespace FinTrack.Api.Tests;

public class AuthenticationTests : IDisposable
{
    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web)
    {
        Converters = { new JsonStringEnumConverter() }
    };

    private readonly Dictionary<string, string?> originalEnvironment = new();

    public AuthenticationTests()
    {
        SetEnvironment("ConnectionStrings__DefaultConnection",
            Environment.GetEnvironmentVariable("FINTRACK_TEST_CONNECTION")
                ?? throw new InvalidOperationException("Set FINTRACK_TEST_CONNECTION to a dedicated PostgreSQL test database."));
        SetEnvironment("Jwt__Issuer", "fintrack-tests");
        SetEnvironment("Jwt__Audience", "fintrack-tests");
        SetEnvironment("Jwt__SigningKey", "test-key-not-for-production-12345678901234567890");
    }

    private void SetEnvironment(string name, string value)
    {
        originalEnvironment[name] = Environment.GetEnvironmentVariable(name);
        Environment.SetEnvironmentVariable(name, value);
    }

    public void Dispose()
    {
        foreach (var (name, value) in originalEnvironment)
            Environment.SetEnvironmentVariable(name, value);
    }

    [Fact]
    public async Task Authentication_flow_uses_database_and_returns_only_safe_user_data()
    {
        await using var factory = new WebApplicationFactory<Program>().WithWebHostBuilder(builder =>
            builder.UseEnvironment("Development"));
        await using (var scope = factory.Services.CreateAsyncScope())
            await scope.ServiceProvider.GetRequiredService<ApplicationDbContext>().Database.MigrateAsync();

        using var client = factory.CreateClient();
        var email = $"test-{Guid.NewGuid():N}@example.com";
        const string password = "Strong-Password123!";
        using var register = await client.PostAsJsonAsync("/api/auth/register",
            new RegisterRequest { Email = email, Password = password, DisplayName = "Test user" });
        Assert.Equal(HttpStatusCode.Created, register.StatusCode);
        var registerJson = await register.Content.ReadAsStringAsync();
        Assert.DoesNotContain("password", registerJson, StringComparison.OrdinalIgnoreCase);
        var created = await register.Content.ReadFromJsonAsync<UserResponse>();
        Assert.NotNull(created);

        using var duplicate = await client.PostAsJsonAsync("/api/auth/register",
            new RegisterRequest { Email = email.ToUpperInvariant(), Password = password });
        Assert.Equal(HttpStatusCode.Conflict, duplicate.StatusCode);

        using var wrong = await client.PostAsJsonAsync("/api/auth/login",
            new LoginRequest { Email = email, Password = "Wrong-Password123!" });
        Assert.Equal(HttpStatusCode.Unauthorized, wrong.StatusCode);
        using var missing = await client.PostAsJsonAsync("/api/auth/login",
            new LoginRequest { Email = "missing@example.com", Password = password });
        Assert.Equal(await wrong.Content.ReadAsStringAsync(), await missing.Content.ReadAsStringAsync());

        using var anonymous = await client.GetAsync("/api/auth/me");
        Assert.Equal(HttpStatusCode.Unauthorized, anonymous.StatusCode);

        using var login = await client.PostAsJsonAsync("/api/auth/login",
            new LoginRequest { Email = email.ToUpperInvariant(), Password = password });
        Assert.Equal(HttpStatusCode.OK, login.StatusCode);
        var credentials = await login.Content.ReadFromJsonAsync<LoginResponse>();
        Assert.NotNull(credentials);
        var jwt = new JwtSecurityTokenHandler().ReadJwtToken(credentials.AccessToken);
        Assert.Equal(created.Id.ToString(), jwt.Subject);
        Assert.InRange(credentials.ExpiresAtUtc, DateTime.UtcNow.AddMinutes(14), DateTime.UtcNow.AddMinutes(16));

        client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", credentials.AccessToken);
        using var me = await client.GetAsync("/api/auth/me");
        Assert.Equal(HttpStatusCode.OK, me.StatusCode);
        var current = await me.Content.ReadFromJsonAsync<UserResponse>();
        Assert.Equal(created, current);
        Assert.DoesNotContain("password", await me.Content.ReadAsStringAsync(), StringComparison.OrdinalIgnoreCase);

        client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", credentials.AccessToken + "invalid");
        using var invalidToken = await client.GetAsync("/api/auth/me");
        Assert.Equal(HttpStatusCode.Unauthorized, invalidToken.StatusCode);
    }

    [Fact]
    public async Task Registration_rejects_invalid_input()
    {
        await using var factory = new WebApplicationFactory<Program>();
        using var client = factory.CreateClient();
        using var response = await client.PostAsJsonAsync("/api/auth/register",
            new RegisterRequest { Email = "not-an-email", Password = "short" });
        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
    }

    [Fact]
    public async Task Login_locks_out_after_repeated_invalid_passwords()
    {
        await using var factory = new WebApplicationFactory<Program>();
        await using (var scope = factory.Services.CreateAsyncScope())
            await scope.ServiceProvider.GetRequiredService<ApplicationDbContext>().Database.MigrateAsync();
        using var client = factory.CreateClient();
        var email = $"test-{Guid.NewGuid():N}@example.com";
        const string password = "Strong-Password123!";
        using var registration = await client.PostAsJsonAsync("/api/auth/register",
            new RegisterRequest { Email = email, Password = password });
        Assert.Equal(HttpStatusCode.Created, registration.StatusCode);
        for (var i = 0; i < 5; i++)
        {
            using var wrong = await client.PostAsJsonAsync("/api/auth/login",
                new LoginRequest { Email = email, Password = "Wrong-Password123!" });
            Assert.Equal(HttpStatusCode.Unauthorized, wrong.StatusCode);
        }

        using var locked = await client.PostAsJsonAsync("/api/auth/login",
            new LoginRequest { Email = email, Password = password });
        Assert.Equal(HttpStatusCode.Unauthorized, locked.StatusCode);
    }

    [Fact]
    public async Task Finance_api_is_user_scoped_and_generates_due_recurring_transactions()
    {
        await using var factory = new WebApplicationFactory<Program>();
        await using (var scope = factory.Services.CreateAsyncScope())
            await scope.ServiceProvider.GetRequiredService<ApplicationDbContext>().Database.MigrateAsync();

        using var owner = await CreateSignedInClient(factory);
        using var otherUser = await CreateSignedInClient(factory);
        var today = DateOnly.FromDateTime(DateTime.UtcNow);

        var categories = await owner.GetFromJsonAsync<List<CategoryResponse>>("/api/categories", JsonOptions);
        Assert.NotNull(categories);
        Assert.Contains(categories, category => category.Name == "Продукти" && category.IsSystem);

        using var categoryResponse = await owner.PostAsJsonAsync("/api/categories",
            new CategoryRequest { Name = "Подорожі", Type = TransactionType.Expense }, JsonOptions);
        Assert.Equal(HttpStatusCode.Created, categoryResponse.StatusCode);
        var category = await categoryResponse.Content.ReadFromJsonAsync<CategoryResponse>(JsonOptions);
        Assert.NotNull(category);

        using var transactionResponse = await owner.PostAsJsonAsync("/api/transactions",
            new TransactionRequest
            {
                Description = "Квитки",
                AmountMinorUnits = 12_550,
                Type = TransactionType.Expense,
                CategoryId = category.Id,
                Date = today
            }, JsonOptions);
        Assert.Equal(HttpStatusCode.Created, transactionResponse.StatusCode);
        var transaction = await transactionResponse.Content.ReadFromJsonAsync<TransactionResponse>(JsonOptions);
        Assert.NotNull(transaction);

        using var inaccessible = await otherUser.GetAsync($"/api/transactions/{transaction.Id}");
        Assert.Equal(HttpStatusCode.NotFound, inaccessible.StatusCode);
        var otherCategories = await otherUser.GetFromJsonAsync<List<CategoryResponse>>("/api/categories", JsonOptions);
        Assert.NotNull(otherCategories);
        Assert.DoesNotContain(otherCategories, item => item.Id == category.Id);
        using var foreignCategoryTransaction = await otherUser.PostAsJsonAsync("/api/transactions",
            new TransactionRequest
            {
                Description = "Не моя категорія",
                AmountMinorUnits = 100,
                Type = TransactionType.Expense,
                CategoryId = category.Id,
                Date = today
            }, JsonOptions);
        Assert.Equal(HttpStatusCode.BadRequest, foreignCategoryTransaction.StatusCode);

        using var typeChange = await owner.PutAsJsonAsync($"/api/categories/{category.Id}",
            new CategoryRequest { Name = category.Name, Type = TransactionType.Income }, JsonOptions);
        Assert.Equal(HttpStatusCode.Conflict, typeChange.StatusCode);
        using var deleteInUseCategory = await owner.DeleteAsync($"/api/categories/{category.Id}");
        Assert.Equal(HttpStatusCode.Conflict, deleteInUseCategory.StatusCode);

        using var budgetResponse = await owner.PutAsJsonAsync($"/api/budgets/{category.Id}",
            new BudgetRequest
            {
                Year = today.Year,
                Month = today.Month,
                LimitMinorUnits = 50_000
            }, JsonOptions);
        Assert.Equal(HttpStatusCode.OK, budgetResponse.StatusCode);
        var budget = await budgetResponse.Content.ReadFromJsonAsync<BudgetResponse>(JsonOptions);
        Assert.NotNull(budget);
        Assert.Equal(50_000, budget.LimitMinorUnits);

        using var recurringResponse = await owner.PostAsJsonAsync("/api/recurring-transactions",
            new RecurringTransactionRequest
            {
                Description = "Проїзний",
                AmountMinorUnits = 8_000,
                Type = TransactionType.Expense,
                CategoryId = category.Id,
                Frequency = RecurrenceFrequency.Monthly,
                Interval = 1,
                StartDate = today
            }, JsonOptions);
        Assert.Equal(HttpStatusCode.Created, recurringResponse.StatusCode);
        var schedule = await recurringResponse.Content.ReadFromJsonAsync<RecurringTransactionResponse>(JsonOptions);
        Assert.NotNull(schedule);

        await using (var scope = factory.Services.CreateAsyncScope())
        {
            var processor = scope.ServiceProvider.GetRequiredService<RecurringTransactionsProcessor>();
            Assert.Equal(1, await processor.ProcessDueAsync(today, CancellationToken.None));
            Assert.Equal(0, await processor.ProcessDueAsync(today, CancellationToken.None));
        }

        var page = await owner.GetFromJsonAsync<TransactionPageResponse>(
            $"/api/transactions?from={today:yyyy-MM-dd}&to={today:yyyy-MM-dd}", JsonOptions);
        Assert.NotNull(page);
        Assert.Equal(2, page.TotalCount);
        Assert.Contains(page.Items, item => item.RecurringTransactionId == schedule.Id);

        var statistics = await owner.GetFromJsonAsync<StatisticsResponse>(
            $"/api/statistics?from={today:yyyy-MM-dd}&to={today:yyyy-MM-dd}", JsonOptions);
        Assert.NotNull(statistics);
        Assert.Equal(20_550, statistics.ExpensesMinorUnits);
        Assert.Single(statistics.ExpensesByCategory);

        var monthlyBudgets = await owner.GetFromJsonAsync<List<BudgetResponse>>(
            $"/api/budgets?year={today.Year}&month={today.Month}", JsonOptions);
        Assert.NotNull(monthlyBudgets);
        var budgetStatus = Assert.Single(monthlyBudgets);
        Assert.Equal(20_550, budgetStatus.SpentMinorUnits);
        Assert.Equal(29_450, budgetStatus.RemainingMinorUnits);

        var otherStatistics = await otherUser.GetFromJsonAsync<StatisticsResponse>(
            $"/api/statistics?from={today:yyyy-MM-dd}&to={today:yyyy-MM-dd}", JsonOptions);
        Assert.NotNull(otherStatistics);
        Assert.Equal(0, otherStatistics.ExpensesMinorUnits);

        using var temporaryTransactionResponse = await owner.PostAsJsonAsync("/api/transactions",
            new TransactionRequest
            {
                Description = "Тимчасовий запис",
                AmountMinorUnits = 100,
                Type = TransactionType.Expense,
                CategoryId = category.Id,
                Date = today
            }, JsonOptions);
        Assert.Equal(HttpStatusCode.Created, temporaryTransactionResponse.StatusCode);
        var temporaryTransaction =
            await temporaryTransactionResponse.Content.ReadFromJsonAsync<TransactionResponse>(JsonOptions);
        Assert.NotNull(temporaryTransaction);
        using var updateTransactionResponse = await owner.PutAsJsonAsync(
            $"/api/transactions/{temporaryTransaction.Id}",
            new TransactionRequest
            {
                Description = "Оновлений запис",
                AmountMinorUnits = 200,
                Type = TransactionType.Expense,
                CategoryId = category.Id,
                Date = today
            }, JsonOptions);
        Assert.Equal(HttpStatusCode.OK, updateTransactionResponse.StatusCode);
        var updatedTransaction =
            await updateTransactionResponse.Content.ReadFromJsonAsync<TransactionResponse>(JsonOptions);
        Assert.NotNull(updatedTransaction);
        Assert.Equal("Оновлений запис", updatedTransaction.Description);
        using var deleteTransactionResponse =
            await owner.DeleteAsync($"/api/transactions/{temporaryTransaction.Id}");
        Assert.Equal(HttpStatusCode.NoContent, deleteTransactionResponse.StatusCode);
        using var deletedTransaction = await owner.GetAsync($"/api/transactions/{temporaryTransaction.Id}");
        Assert.Equal(HttpStatusCode.NotFound, deletedTransaction.StatusCode);

        using var deleteBudgetResponse = await owner.DeleteAsync($"/api/budgets/{budget.Id}");
        Assert.Equal(HttpStatusCode.NoContent, deleteBudgetResponse.StatusCode);

        using var otherBudgets = await otherUser.GetFromJsonAsync<JsonDocument>(
            $"/api/budgets?year={today.Year}&month={today.Month}");
        Assert.NotNull(otherBudgets);
        Assert.Empty(otherBudgets.RootElement.EnumerateArray());
    }

    [Fact]
    public async Task Finance_endpoints_require_authentication()
    {
        await using var factory = new WebApplicationFactory<Program>();
        using var client = factory.CreateClient();

        using var transactions = await client.GetAsync("/api/transactions");
        using var categories = await client.GetAsync("/api/categories");
        using var budgets = await client.GetAsync("/api/budgets");
        using var statistics = await client.GetAsync("/api/statistics?from=2026-01-01&to=2026-01-31");
        using var recurring = await client.GetAsync("/api/recurring-transactions");

        Assert.Equal(HttpStatusCode.Unauthorized, transactions.StatusCode);
        Assert.Equal(HttpStatusCode.Unauthorized, categories.StatusCode);
        Assert.Equal(HttpStatusCode.Unauthorized, budgets.StatusCode);
        Assert.Equal(HttpStatusCode.Unauthorized, statistics.StatusCode);
        Assert.Equal(HttpStatusCode.Unauthorized, recurring.StatusCode);
    }

    [Fact]
    public async Task Authentication_endpoints_limit_requests()
    {
        await using var factory = new WebApplicationFactory<Program>();
        using var client = factory.CreateClient();
        for (var i = 0; i < 10; i++)
        {
            using var response = await client.PostAsJsonAsync("/api/auth/register",
                new RegisterRequest { Email = "invalid", Password = "short" });
            Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
        }
        using var limited = await client.PostAsJsonAsync("/api/auth/login",
            new LoginRequest { Email = "invalid", Password = "short" });
        Assert.Equal(HttpStatusCode.TooManyRequests, limited.StatusCode);
    }

    [Fact]
    public async Task Swagger_ui_and_bearer_documentation_are_available_in_development()
    {
        await using var factory = new WebApplicationFactory<Program>().WithWebHostBuilder(builder =>
            builder.UseEnvironment("Development"));
        using var client = factory.CreateClient();
        using var ui = await client.GetAsync("/swagger/index.html");
        Assert.Equal(HttpStatusCode.OK, ui.StatusCode);
        Assert.Contains("swagger-ui", await ui.Content.ReadAsStringAsync());
        using var configuration = await client.GetAsync("/swagger/index.js");
        Assert.Equal(HttpStatusCode.OK, configuration.StatusCode);
        Assert.Contains("/openapi/v1.json", await configuration.Content.ReadAsStringAsync());
        using var asset = await client.GetAsync("/swagger/swagger-ui-bundle.js");
        Assert.Equal(HttpStatusCode.OK, asset.StatusCode);

        using var document = await client.GetFromJsonAsync<JsonDocument>("/openapi/v1.json");
        Assert.NotNull(document);
        var root = document.RootElement;
        Assert.Equal("bearer", root.GetProperty("components").GetProperty("securitySchemes")
            .GetProperty("Bearer").GetProperty("scheme").GetString());
        var paths = root.GetProperty("paths");
        Assert.True(paths.GetProperty("/api/auth/me").GetProperty("get").TryGetProperty("security", out var security));
        Assert.True(security[0].TryGetProperty("Bearer", out _));
        Assert.False(paths.GetProperty("/api/auth/register").GetProperty("post").TryGetProperty("security", out _));
    }

    [Fact]
    public async Task Swagger_ui_and_openapi_are_not_available_in_production()
    {
        await using var factory = new WebApplicationFactory<Program>().WithWebHostBuilder(builder =>
            builder.UseEnvironment("Production"));
        using var client = factory.CreateClient();
        using var ui = await client.GetAsync("/swagger/index.html");
        using var document = await client.GetAsync("/openapi/v1.json");
        Assert.Equal(HttpStatusCode.NotFound, ui.StatusCode);
        Assert.Equal(HttpStatusCode.NotFound, document.StatusCode);
    }

    private static async Task<HttpClient> CreateSignedInClient(WebApplicationFactory<Program> factory)
    {
        var client = factory.CreateClient();
        var email = $"finance-{Guid.NewGuid():N}@example.com";
        const string password = "Strong-Password123!";
        using var registration = await client.PostAsJsonAsync("/api/auth/register",
            new RegisterRequest { Email = email, Password = password });
        Assert.Equal(HttpStatusCode.Created, registration.StatusCode);
        var user = await registration.Content.ReadFromJsonAsync<UserResponse>();
        Assert.NotNull(user);

        using var login = await client.PostAsJsonAsync("/api/auth/login",
            new LoginRequest { Email = email, Password = password });
        Assert.Equal(HttpStatusCode.OK, login.StatusCode);
        var credentials = await login.Content.ReadFromJsonAsync<LoginResponse>();
        Assert.NotNull(credentials);
        client.DefaultRequestHeaders.Authorization =
            new AuthenticationHeaderValue("Bearer", credentials.AccessToken);
        return client;
    }
}
